package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.*;
import com.example.librarymanagementsystem.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AcquisitionServiceTest {
 @Mock private AcquisitionSupplierRepository supplierRepository;
 @Mock private AcquisitionFundRepository fundRepository;
 @Mock private AcquisitionOrderRepository orderRepository;
 @Mock private AcquisitionOrderLineRepository lineRepository;
 @Mock private BookRepository bookRepository;
 @Mock private InventoryService inventoryService;
 @InjectMocks private AcquisitionService service;

 @Test
 void approvalRejectsOrdersThatExceedUncommittedFundBudget(){
  AcquisitionOrder order=order();order.setStatus(AcquisitionOrder.Status.DRAFT);
  order.getLines().add(line(order,3,"5.00"));
  AcquisitionFund fund=fund("10.00","0.00");
  when(orderRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(order));
  when(fundRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(fund));

  assertThrows(IllegalStateException.class,()->service.approveOrder(7L,"librarian"));
  assertEquals(AcquisitionOrder.Status.DRAFT,order.getStatus());
  assertEquals(new BigDecimal("0.00"),fund.getCommittedAmount());
 }

 @Test
 void partialReceivingUpdatesStockAndMovesBudgetFromCommittedToSpent(){
  AcquisitionOrder order=order();order.setStatus(AcquisitionOrder.Status.APPROVED);
  AcquisitionOrderLine line=line(order,4,"5.00");line.setId(9L);line.setReceivedQuantity(0);
  order.getLines().add(line);
  AcquisitionFund fund=fund("100.00","20.00");
  when(orderRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(order));
  when(lineRepository.findByIdAndOrderId(9L,7L)).thenReturn(Optional.of(line));
  when(fundRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(fund));
  when(orderRepository.save(any(AcquisitionOrder.class))).thenAnswer(invocation->invocation.getArgument(0));

  AcquisitionOrder result=service.receiveLine(7L,9L,2,"librarian");

  assertEquals(2,line.getReceivedQuantity());
  assertEquals(AcquisitionOrder.Status.PARTIALLY_RECEIVED,result.getStatus());
  assertEquals(new BigDecimal("10.00"),fund.getCommittedAmount());
  assertEquals(new BigDecimal("10.00"),fund.getSpentAmount());
  verify(inventoryService).adjustStock(3L,2,InventoryMovement.Reason.PURCHASE,"librarian","PO:PO-2026-001");
 }

 @Test
 void receivingMoreThanOutstandingQuantityIsRejected(){
  AcquisitionOrder order=order();order.setStatus(AcquisitionOrder.Status.APPROVED);
  AcquisitionOrderLine line=line(order,2,"5.00");line.setId(9L);line.setReceivedQuantity(1);
  when(orderRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(order));
  when(lineRepository.findByIdAndOrderId(9L,7L)).thenReturn(Optional.of(line));

  assertThrows(IllegalArgumentException.class,()->service.receiveLine(7L,9L,2,"librarian"));
  verifyNoInteractions(inventoryService);
 }


 @Test
 void fullyReceivingAnOrderMovesItToReceivedAndSettlesCommittedBudget(){
  AcquisitionOrder order=order();order.setStatus(AcquisitionOrder.Status.APPROVED);
  AcquisitionOrderLine line=line(order,2,"5.00");line.setId(9L);line.setReceivedQuantity(0);
  order.getLines().add(line);
  AcquisitionFund fund=fund("100.00","10.00");
  when(orderRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(order));
  when(lineRepository.findByIdAndOrderId(9L,7L)).thenReturn(Optional.of(line));
  when(fundRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(fund));
  when(lineRepository.save(any(AcquisitionOrderLine.class))).thenAnswer(invocation->invocation.getArgument(0));
  when(orderRepository.save(any(AcquisitionOrder.class))).thenAnswer(invocation->invocation.getArgument(0));

  AcquisitionOrder result=service.receiveLine(7L,9L,2,"librarian");

  assertEquals(2,line.getReceivedQuantity());
  assertEquals(AcquisitionOrder.Status.RECEIVED,result.getStatus());
  assertEquals(new BigDecimal("0.00"),fund.getCommittedAmount());
  assertEquals(new BigDecimal("10.00"),fund.getSpentAmount());
  verify(inventoryService).adjustStock(3L,2,InventoryMovement.Reason.PURCHASE,"librarian","PO:PO-2026-001");
 }

 @Test
 void zeroQuantityReceiptIsRejectedBeforeLockingOrder(){
  assertThrows(IllegalArgumentException.class,()->service.receiveLine(7L,9L,0,"librarian"));
  verifyNoInteractions(orderRepository,lineRepository,fundRepository,inventoryService);
 }

 @Test
 void completedOrderCannotReceiveAdditionalStock(){
  AcquisitionOrder order=order();order.setStatus(AcquisitionOrder.Status.RECEIVED);
  when(orderRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(order));

  assertThrows(IllegalStateException.class,()->service.receiveLine(7L,9L,1,"librarian"));

  verifyNoInteractions(lineRepository,fundRepository,inventoryService);
 }

 @Test
 void lineNotBelongingToOrderCannotChangeStockOrBudget(){
  AcquisitionOrder order=order();order.setStatus(AcquisitionOrder.Status.APPROVED);
  when(orderRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(order));
  when(lineRepository.findByIdAndOrderId(99L,7L)).thenReturn(Optional.empty());

  assertThrows(com.example.librarymanagementsystem.exception.ResourceNotFoundException.class,
          ()->service.receiveLine(7L,99L,1,"librarian"));

  verifyNoInteractions(fundRepository,inventoryService);
 }


 @Test
 void inventoryFailureDoesNotPersistReceiptOrConsumeFund(){
  AcquisitionOrder order=order();order.setStatus(AcquisitionOrder.Status.APPROVED);
  AcquisitionOrderLine line=line(order,3,"5.00");line.setId(9L);line.setReceivedQuantity(0);
  order.getLines().add(line);
  when(orderRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(order));
  when(lineRepository.findByIdAndOrderId(9L,7L)).thenReturn(Optional.of(line));
  doThrow(new IllegalStateException("Inventory unavailable")).when(inventoryService)
          .adjustStock(3L,1,InventoryMovement.Reason.PURCHASE,"librarian","PO:PO-2026-001");

  assertThrows(IllegalStateException.class,()->service.receiveLine(7L,9L,1,"librarian"));

  assertEquals(0,line.getReceivedQuantity());
  assertEquals(AcquisitionOrder.Status.APPROVED,order.getStatus());
  verifyNoInteractions(fundRepository);
  verify(lineRepository,never()).save(any(AcquisitionOrderLine.class));
  verify(orderRepository,never()).save(any(AcquisitionOrder.class));
 }

 private AcquisitionOrder order(){
  AcquisitionFund fund=fund("100.00","0.00");fund.setId(2L);
  AcquisitionOrder order=new AcquisitionOrder();order.setId(7L);order.setOrderNumber("PO-2026-001");order.setFund(fund);return order;
 }
 private AcquisitionFund fund(String allocated,String committed){
  AcquisitionFund fund=new AcquisitionFund();fund.setId(2L);fund.setAllocatedAmount(new BigDecimal(allocated));fund.setCommittedAmount(new BigDecimal(committed));fund.setSpentAmount(new BigDecimal("0.00"));return fund;
 }
 private AcquisitionOrderLine line(AcquisitionOrder order,int quantity,String cost){
  Book book=new Book();book.setId(3L);
  AcquisitionOrderLine line=new AcquisitionOrderLine();line.setOrder(order);line.setBook(book);line.setOrderedQuantity(quantity);line.setUnitCost(new BigDecimal(cost));return line;
 }
}