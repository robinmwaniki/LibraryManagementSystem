package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.MarcRecord;
import com.example.librarymanagementsystem.repository.MarcRecordRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MarcXmlServiceTest {
    private static final String XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <collection xmlns="http://www.loc.gov/MARC21/slim">
              <record>
                <leader>00000nam a2200000 i 4500</leader>
                <controlfield tag="001">rec-100</controlfield>
                <datafield tag="245" ind1="1" ind2="0">
                  <subfield code="a">Library Systems</subfield>
                  <subfield code="b">An Introduction</subfield>
                </datafield>
                <datafield tag="650" ind1=" " ind2="0">
                  <subfield code="a">Libraries</subfield>
                </datafield>
                <datafield tag="650" ind1=" " ind2="0">
                  <subfield code="a">Information systems</subfield>
                </datafield>
              </record>
            </collection>
            """;

    @Mock private MarcRecordRepository repository;
    @InjectMocks private MarcXmlService service;

    @Test
    void importsMARCRecordAndPreservesRepeatableFieldsAndSubfields() {
        MockMultipartFile file = file(XML);

        MarcXmlImportSummary summary = service.importCollection(file);

        assertEquals(1, summary.imported());
        assertEquals(List.of("rec-100"), summary.recordControlNumbers());
        verify(repository).saveAll(argThat(records -> {
            MarcRecord record = records.iterator().next();
            return record.getMarcXml().contains("An Introduction")
                    && count(record.getMarcXml(), "tag=\"650\"") == 2
                    && record.getMarcXml().contains("code=\"b\"");
        }));
    }

    @Test
    void rejectsDuplicateControlNumbersWithinFileWithoutSavingAnyRecords() {
        String duplicate = XML.replace("</collection>",
                XML.substring(XML.indexOf("<record>"), XML.indexOf("</record>") + 9) + "</collection>");
        assertThrows(IllegalArgumentException.class, () -> service.importCollection(file(duplicate)));
        verify(repository, never()).saveAll(any(Iterable.class));
    }

    @Test
    void rejectsExternalEntityDeclarations() {
        String xxe = """
                <?xml version="1.0"?>
                <!DOCTYPE collection [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
                <collection xmlns="http://www.loc.gov/MARC21/slim">&xxe;</collection>
                """;
        assertThrows(IllegalArgumentException.class, () -> service.importCollection(file(xxe)));
        verify(repository, never()).saveAll(any(Iterable.class));
    }

    @Test
    void rejectsEmptyAndOversizedUploadsBeforeQueryingTheCatalogue() {
        MockMultipartFile empty = new MockMultipartFile("file", "empty.xml", "application/xml", new byte[0]);
        MockMultipartFile oversized = new MockMultipartFile("file", "large.xml", "application/xml",
                new byte[10 * 1024 * 1024 + 1]);

        assertThrows(IllegalArgumentException.class, () -> service.importCollection(empty));
        assertThrows(IllegalArgumentException.class, () -> service.importCollection(oversized));
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsMalformedXmlAndUnexpectedCollectionNamespaceWithoutSaving() {
        assertThrows(IllegalArgumentException.class,
                () -> service.importCollection(file("<collection><record></collection>")));
        assertThrows(IllegalArgumentException.class,
                () -> service.importCollection(file("<collection xmlns=\"urn:unexpected\"/>")));

        verify(repository, never()).saveAll(any(Iterable.class));
        verify(repository, never()).findByRecordControlNumberIn(anySet());
    }

    @Test
    void rejectsRecordsWithInvalidLeaderOrMalformedFieldMetadata() {
        String invalidLeader = XML.replace("00000nam a2200000 i 4500", "short");
        String invalidIndicators = XML.replace("ind1=\"1\" ind2=\"0\"", "ind1=\"12\" ind2=\"0\"");
        String invalidSubfieldCode = XML.replace("code=\"a\"", "code=\"ab\"");

        assertThrows(IllegalArgumentException.class, () -> service.importCollection(file(invalidLeader)));
        assertThrows(IllegalArgumentException.class, () -> service.importCollection(file(invalidIndicators)));
        assertThrows(IllegalArgumentException.class, () -> service.importCollection(file(invalidSubfieldCode)));

        verify(repository, never()).saveAll(any(Iterable.class));
        verify(repository, never()).findByRecordControlNumberIn(anySet());
    }

    @Test
    void rejectsControlNumbersAlreadyPresentInCatalogueWithoutSaving() {
        MarcRecord existing = new MarcRecord();
        existing.setRecordControlNumber("rec-100");
        when(repository.findByRecordControlNumberIn(anySet())).thenReturn(List.of(existing));

        assertThrows(IllegalArgumentException.class, () -> service.importCollection(file(XML)));

        verify(repository).findByRecordControlNumberIn(argThat(numbers -> numbers.contains("rec-100")));
        verify(repository, never()).saveAll(any(Iterable.class));
    }

    @Test
    void exportWrapsStoredRecordsInMARC21Collection() {
        MarcRecord record = new MarcRecord();
        record.setMarcXml("<record xmlns=\"http://www.loc.gov/MARC21/slim\"><leader>00000nam a2200000 i 4500</leader></record>");
        when(repository.findAllByOrderByRecordControlNumberAsc()).thenReturn(List.of(record));

        String exported = service.exportCollection();

        assertTrue(exported.contains("<collection xmlns=\"http://www.loc.gov/MARC21/slim\">"));
        assertTrue(exported.contains("<leader>00000nam a2200000 i 4500</leader>"));
        assertTrue(exported.endsWith("</collection>"));
    }

    private MockMultipartFile file(String xml) {
        return new MockMultipartFile("file", "catalogue.xml", "application/xml",
                xml.getBytes(StandardCharsets.UTF_8));
    }

    private int count(String value, String needle) {
        return (value.length() - value.replace(needle, "").length()) / needle.length();
    }
}