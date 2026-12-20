package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.MarcRecord;
import com.example.librarymanagementsystem.repository.MarcRecordRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.w3c.dom.*;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional
public class MarcXmlService {
    private static final String MARC_NS = "http://www.loc.gov/MARC21/slim";
    private static final long MAX_UPLOAD_BYTES = 10L * 1024 * 1024;
    private static final int MAX_RECORDS = 2_000;

    private final MarcRecordRepository marcRecordRepository;

    public MarcXmlImportSummary importCollection(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Choose a non-empty MARCXML file.");
        }
        if (file.getSize() > MAX_UPLOAD_BYTES) {
            throw new IllegalArgumentException("MARCXML files must be 10 MB or smaller.");
        }

        List<MarcRecord> records = parse(file);
        if (records.isEmpty()) {
            throw new IllegalArgumentException("The MARCXML collection contains no records.");
        }
        if (records.size() > MAX_RECORDS) {
            throw new IllegalArgumentException("A single import may contain at most 2,000 records.");
        }

        Set<String> seen = new HashSet<>();
        for (MarcRecord record : records) {
            String control = record.getRecordControlNumber();
            if (!seen.add(control)) {
                throw new IllegalArgumentException("Duplicate MARC control number in upload: " + control
                        + ". No records were imported.");
            }
        }
        Set<String> existing = records.isEmpty() ? Set.of()
                : marcRecordRepository.findByRecordControlNumberIn(seen).stream()
                        .map(MarcRecord::getRecordControlNumber).collect(java.util.stream.Collectors.toSet());
        if (!existing.isEmpty()) {
            throw new IllegalArgumentException("MARC control number already exists in catalogue: "
                    + existing.iterator().next() + ". No records were imported.");
        }

        marcRecordRepository.saveAll(records);
        return new MarcXmlImportSummary(records.size(),
                records.stream().map(MarcRecord::getRecordControlNumber).toList());
    }

    @Transactional(readOnly = true)
    public String exportCollection() {
        List<MarcRecord> records = marcRecordRepository.findAllByOrderByRecordControlNumberAsc();
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>");
        xml.append("<collection xmlns=\"").append(MARC_NS).append("\">");
        for (MarcRecord record : records) {
            xml.append(record.getMarcXml());
        }
        return xml.append("</collection>").toString();
    }

    private List<MarcRecord> parse(MultipartFile file) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            Document document = factory.newDocumentBuilder().parse(
                    new InputSource(new StringReader(new String(file.getBytes(), StandardCharsets.UTF_8))));
            Element root = document.getDocumentElement();
            if (!"collection".equals(root.getLocalName()) || !MARC_NS.equals(root.getNamespaceURI())) {
                throw new IllegalArgumentException("Expected a MARC21 slim XML collection.");
            }

            List<MarcRecord> result = new ArrayList<>();
            NodeList children = root.getChildNodes();
            for (int i = 0; i < children.getLength(); i++) {
                Node node = children.item(i);
                if (!(node instanceof Element element)) continue;
                if (!"record".equals(element.getLocalName()) || !MARC_NS.equals(element.getNamespaceURI())) {
                    throw new IllegalArgumentException("Collection contains an unexpected element.");
                }
                result.add(toRecord(element));
                if (result.size() > MAX_RECORDS) {
                    throw new IllegalArgumentException("A single import may contain at most 2,000 records.");
                }
            }
            return result;
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("MARCXML could not be parsed. Check XML syntax and encoding.", ex);
        }
    }

    private MarcRecord toRecord(Element element) throws Exception {
        String leader = textOfFirst(element, "leader");
        if (leader == null || leader.length() != 24) {
            throw new IllegalArgumentException("Each MARC21 record must contain a 24-character leader.");
        }
        String controlNumber = null;
        NodeList controls = element.getElementsByTagNameNS(MARC_NS, "controlfield");
        for (int i = 0; i < controls.getLength(); i++) {
            Element control = (Element) controls.item(i);
            if ("001".equals(control.getAttribute("tag"))) {
                controlNumber = control.getTextContent().trim();
                break;
            }
        }
        if (controlNumber == null || controlNumber.isBlank() || controlNumber.length() > 24) {
            throw new IllegalArgumentException("Each MARC21 record must contain a valid 001 control number (1-24 characters).");
        }

        NodeList dataFields = element.getElementsByTagNameNS(MARC_NS, "datafield");
        for (int i = 0; i < dataFields.getLength(); i++) {
            Element field = (Element) dataFields.item(i);
            if (!field.getAttribute("tag").matches("\\d{3}")
                    || field.getAttribute("ind1").length() != 1
                    || field.getAttribute("ind2").length() != 1) {
                throw new IllegalArgumentException("Data fields require a three-digit tag and two one-character indicators.");
            }
            NodeList subfields = field.getElementsByTagNameNS(MARC_NS, "subfield");
            for (int j = 0; j < subfields.getLength(); j++) {
                Element subfield = (Element) subfields.item(j);
                if (subfield.getAttribute("code").length() != 1) {
                    throw new IllegalArgumentException("MARC subfield codes must contain exactly one character.");
                }
            }
        }

        TransformerFactory transformerFactory = TransformerFactory.newInstance();
        transformerFactory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        transformerFactory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
        Transformer transformer = transformerFactory.newTransformer();
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
        transformer.setOutputProperty(OutputKeys.INDENT, "no");
        StringWriter writer = new StringWriter();
        transformer.transform(new DOMSource(element), new StreamResult(writer));

        MarcRecord record = new MarcRecord();
        record.setRecordControlNumber(controlNumber);
        record.setLeader(leader);
        record.setMarcXml(writer.toString());
        return record;
    }

    private String textOfFirst(Element parent, String localName) {
        NodeList nodes = parent.getElementsByTagNameNS(MARC_NS, localName);
        return nodes.getLength() == 0 ? null : nodes.item(0).getTextContent();
    }
}