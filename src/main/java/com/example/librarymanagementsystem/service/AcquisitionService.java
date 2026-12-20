package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.exception.ResourceNotFoundException;
import com.example.librarymanagementsystem.model.*;
import com.example.librarymanagementsystem.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional
public class AcquisitionService {
 private final AcquisitionSupplierRepository supplierRepository;
 private final AcquisitionFundRepository fundRepository;
 private final AcquisitionOrderRepository orderRepository;
 private final AcquisitionOrderLineRepository lineRepository;
 private final BookRepository bookRepository;
 private final InventoryService inventoryService;
 private AuditService auditService;
 @org.springframework.beans.factory.annotation.Autowired(required=false)
 public void setAuditService(AuditService auditService){this.auditService=auditService;}

 public AcquisitionSupplier createSupplier(SupplierRequest request){
  String name=required(request.name(),"Supplier name",180);
  if(supplierRepository.existsByNameIgnoreCase(name))throw new IllegalArgumentException("A supplier with this name already exists.");
  AcquisitionSupplier s=new AcquisitionSupplier();s.setName(name);s.setContactName(optional(request.contactName(),180));s.setEmail(optional(request.email(),180));s.setPhone(optional(request.phone(),40));s.setAddress(optional(request.address(),500));
  return supplierRepository.save(s);
 }
 public AcquisitionFund createFund(FundRequest request){
  String code=required(request.code(),"Fund code",30).toUpperCase();
  if(fundRepository.existsByCodeIgnoreCase(code))throw new IllegalArgumentException("A fund with this code already exists.");
  BigDecimal allocated=money(request.allocatedAmount());
  if(allocated.signum()<=0)throw new IllegalArgumentException("Fund allocation must be greater than zero.");
  String currency=required(request.currency()==null?"KES":request.currency(),"Currency",3).toUpperCase();
  if(!currency.matches("[A-Z]{3}"))throw new IllegalArgumentException("Currency must be a three-letter ISO code.");
  AcquisitionFund f=new AcquisitionFund();f.setCode(code);f.setName(required(request.name(),"Fund name",160));f.setAllocatedAmount(allocated);f.setCurrency(currency);
  return fundRepository.save(f);
 }
 public AcquisitionOrder createOrder(OrderRequest request,String actor){
  if(request.lines()==null||request.lines().isEmpty())throw new IllegalArgumentException("A purchase order needs at least one line.");
  AcquisitionSupplier supplier=supplierRepository.findById(request.supplierId()).orElseThrow(()->new ResourceNotFoundException("Supplier not found."));
  if(!supplier.isActive())throw new IllegalStateException("Inactive suppliers cannot receive new purchase orders.");
  AcquisitionFund fund=fundRepository.findById(request.fundId()).orElseThrow(()->new ResourceNotFoundException("Acquisition fund not found."));
  if(!fund.isActive())throw new IllegalStateException("Inactive funds cannot receive new purchase orders.");
  String number=required(request.orderNumber(),"Order number",40);
  if(orderRepository.existsByOrderNumberIgnoreCase(number))throw new IllegalArgumentException("Purchase order number already exists.");
  AcquisitionOrder order=new AcquisitionOrder();order.setOrderNumber(number);order.setSupplier(supplier);order.setFund(fund);order.setCreatedBy(required(actor,"Actor",120));order.setStatus(AcquisitionOrder.Status.DRAFT);
  for(OrderLineRequest item:request.lines()){
   if(item.quantity()<=0)throw new IllegalArgumentException("Ordered quantity must be positive.");
   BigDecimal cost=money(item.unitCost());if(cost.signum()<=0)throw new IllegalArgumentException("Unit cost must be greater than zero.");
   Book book=bookRepository.findById(item.bookId()).orElseThrow(()->new ResourceNotFoundException("Book not found: "+item.bookId()));
   AcquisitionOrderLine line=new AcquisitionOrderLine();line.setOrder(order);line.setBook(book);line.setOrderedQuantity(item.quantity());line.setReceivedQuantity(0);line.setUnitCost(cost);order.getLines().add(line);
  }
  return orderRepository.save(order);
 }
 public AcquisitionOrder approveOrder(Long orderId,String actor){
  AcquisitionOrder order=lockedOrder(orderId);
  if(order.getStatus()!=AcquisitionOrder.Status.DRAFT)throw new IllegalStateException("Only draft purchase orders can be approved.");
  AcquisitionFund fund=fundRepository.findByIdForUpdate(order.getFund().getId()).orElseThrow();
  BigDecimal total=order.getLines().stream().map(AcquisitionOrderLine::getLineTotal).reduce(BigDecimal.ZERO,BigDecimal::add);
  BigDecimal available=fund.getAllocatedAmount().subtract(fund.getCommittedAmount()).subtract(fund.getSpentAmount());
  if(total.compareTo(available)>0)throw new IllegalStateException("The fund does not have enough uncommitted budget for this order.");
  fund.setCommittedAmount(fund.getCommittedAmount().add(total));
  order.setStatus(AcquisitionOrder.Status.APPROVED);order.setApprovedBy(required(actor,"Actor",120));order.setApprovedAt(LocalDateTime.now());
  audit("PURCHASE_ORDER_APPROVED",order.getId(),"status=DRAFT","status=APPROVED,total="+total);
  return orderRepository.save(order);
 }
 public AcquisitionOrder receiveLine(Long orderId,Long lineId,int quantity,String actor){
  if(quantity<=0)throw new IllegalArgumentException("Received quantity must be positive.");
  AcquisitionOrder order=lockedOrder(orderId);
  if(order.getStatus()!=AcquisitionOrder.Status.APPROVED&&order.getStatus()!=AcquisitionOrder.Status.PARTIALLY_RECEIVED)throw new IllegalStateException("Only approved, not-yet-complete orders can be received.");
  AcquisitionOrderLine line=lineRepository.findByIdAndOrderId(lineId,orderId).orElseThrow(()->new ResourceNotFoundException("Purchase order line not found."));
  int outstanding=line.getOrderedQuantity()-line.getReceivedQuantity();
  if(quantity>outstanding)throw new IllegalArgumentException("Received quantity exceeds the outstanding quantity ("+outstanding+").");
  String receivingActor=required(actor,"Actor",120);
  inventoryService.adjustStock(line.getBook().getId(),quantity,InventoryMovement.Reason.PURCHASE,receivingActor,"PO:"+order.getOrderNumber());
  AcquisitionFund fund=fundRepository.findByIdForUpdate(order.getFund().getId()).orElseThrow();
  BigDecimal value=line.getUnitCost().multiply(BigDecimal.valueOf(quantity));
  fund.setCommittedAmount(fund.getCommittedAmount().subtract(value));
  fund.setSpentAmount(fund.getSpentAmount().add(value));
  line.setReceivedQuantity(line.getReceivedQuantity()+quantity);lineRepository.save(line);
  boolean complete=order.getLines().stream().allMatch(l->l.getReceivedQuantity()==l.getOrderedQuantity());
  order.setStatus(complete?AcquisitionOrder.Status.RECEIVED:AcquisitionOrder.Status.PARTIALLY_RECEIVED);
  audit("PURCHASE_ORDER_RECEIVED",order.getId(),null,"lineId="+lineId+",quantity="+quantity+",amount="+value+",status="+order.getStatus());
  return orderRepository.save(order);
 }
 private AcquisitionOrder lockedOrder(Long id){return orderRepository.findByIdForUpdate(id).orElseThrow(()->new ResourceNotFoundException("Purchase order not found."));}
 private BigDecimal money(BigDecimal value){if(value==null||value.scale()>2)throw new IllegalArgumentException("Money values must be provided to two decimal places or fewer.");return value.setScale(2,java.math.RoundingMode.UNNECESSARY);}
 private String required(String value,String field,int max){if(value==null||value.isBlank()||value.trim().length()>max)throw new IllegalArgumentException(field+" is required and must be at most "+max+" characters.");return value.trim();}
 private String optional(String value,int max){if(value==null||value.isBlank())return null;if(value.trim().length()>max)throw new IllegalArgumentException("Value must be at most "+max+" characters.");return value.trim();}
 private void audit(String action,Long id,String before,String after){if(auditService!=null)auditService.record(action,"ACQUISITION_ORDER",id,before,after);}
 public record SupplierRequest(String name,String contactName,String email,String phone,String address){}
 public record FundRequest(String code,String name,BigDecimal allocatedAmount,String currency){}
 public record OrderRequest(String orderNumber,Long supplierId,Long fundId,java.util.List<OrderLineRequest> lines){}
 public record OrderLineRequest(Long bookId,int quantity,BigDecimal unitCost){}
}