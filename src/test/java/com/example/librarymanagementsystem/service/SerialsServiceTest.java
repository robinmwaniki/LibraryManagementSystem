package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.SerialIssue;
import com.example.librarymanagementsystem.model.SerialSubscription;
import com.example.librarymanagementsystem.repository.SerialIssueRepository;
import com.example.librarymanagementsystem.repository.SerialSubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.time.LocalDate;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SerialsServiceTest {
 @Mock private SerialSubscriptionRepository subscriptions;
 @Mock private SerialIssueRepository issues;
 @InjectMocks private SerialsService service;

 @Test void schedulesIssueAndRejectsDuplicateIssueNumber(){
  SerialSubscription subscription=subscription();
  when(subscriptions.findById(4L)).thenReturn(Optional.of(subscription));
  when(issues.existsBySubscriptionIdAndIssueNumberIgnoreCase(4L,"Vol 12 No 3")).thenReturn(false);
  when(issues.save(any(SerialIssue.class))).thenAnswer(invocation->invocation.getArgument(0));
  SerialIssue saved=service.scheduleIssue(4L,new SerialsService.IssueRequest("Vol 12 No 3",LocalDate.of(2027,1,1)));
  assertEquals(SerialIssue.Status.EXPECTED,saved.getStatus());
  assertEquals("Vol 12 No 3",saved.getIssueNumber());
  when(issues.existsBySubscriptionIdAndIssueNumberIgnoreCase(4L,"Vol 12 No 3")).thenReturn(true);
  assertThrows(IllegalArgumentException.class,()->service.scheduleIssue(4L,new SerialsService.IssueRequest("Vol 12 No 3",LocalDate.of(2027,1,1))));
 }

 @Test void missingIssueCanBeClaimedAndThenReceived(){
  SerialIssue issue=issue(SerialIssue.Status.MISSING);
  when(issues.findByIdAndSubscriptionIdForUpdate(8L,4L)).thenReturn(Optional.of(issue));
  when(issues.save(any(SerialIssue.class))).thenAnswer(invocation->invocation.getArgument(0));
  SerialIssue claimed=service.claimMissingIssue(4L,8L,"CLAIM-001","Not received from supplier");
  assertEquals(SerialIssue.Status.CLAIMED,claimed.getStatus());
  assertEquals("CLAIM-001",claimed.getClaimReference());
  SerialIssue received=service.receiveIssue(4L,8L,LocalDate.of(2027,1,8));
  assertEquals(SerialIssue.Status.RECEIVED,received.getStatus());
  assertEquals(LocalDate.of(2027,1,8),received.getReceivedDate());
 }

 @Test void cannotClaimAnIssueThatWasNotMarkedMissing(){
  SerialIssue issue=issue(SerialIssue.Status.EXPECTED);
  when(issues.findByIdAndSubscriptionIdForUpdate(9L,4L)).thenReturn(Optional.of(issue));
  assertThrows(IllegalStateException.class,()->service.claimMissingIssue(4L,9L,"CLAIM-2",null));
 }


 @Test void rejectsInvalidSubscriptionDatesAndIssnBeforeSaving(){
  LocalDate start=LocalDate.of(2026,1,1);
  assertThrows(IllegalArgumentException.class,()->service.createSubscription(
   new SerialsService.SubscriptionRequest("Journal","1234-5678","Publisher",null,start,start.minusDays(1),SerialSubscription.Frequency.MONTHLY)));
  assertThrows(IllegalArgumentException.class,()->service.createSubscription(
   new SerialsService.SubscriptionRequest("Journal","12-INVALID","Publisher",null,start,null,SerialSubscription.Frequency.MONTHLY)));
  verifyNoInteractions(subscriptions);
 }

 @Test void rejectsSchedulingForInactiveSubscriptionAndMissingExpectedDate(){
  SerialSubscription inactive=subscription();inactive.setActive(false);
  when(subscriptions.findById(4L)).thenReturn(Optional.of(inactive));
  assertThrows(IllegalStateException.class,()->service.scheduleIssue(4L,
   new SerialsService.IssueRequest("Vol 12 No 4",LocalDate.of(2027,2,1))));
  verifyNoInteractions(issues);

  SerialSubscription active=subscription();
  when(subscriptions.findById(5L)).thenReturn(Optional.of(active));
  assertThrows(IllegalArgumentException.class,()->service.scheduleIssue(5L,
   new SerialsService.IssueRequest("Vol 12 No 4",null)));
  verify(issues,never()).save(any(SerialIssue.class));
 }

 private SerialSubscription subscription(){
  SerialSubscription s=new SerialSubscription();s.setId(4L);s.setTitle("Library Review");s.setStartDate(LocalDate.of(2026,1,1));s.setFrequency(SerialSubscription.Frequency.MONTHLY);return s;
 }
 private SerialIssue issue(SerialIssue.Status status){
  SerialIssue issue=new SerialIssue();issue.setId(8L);issue.setSubscription(subscription());issue.setIssueNumber("12-3");issue.setExpectedDate(LocalDate.of(2026,12,1));issue.setStatus(status);return issue;
 }

 @Test void marksExpectedIssueMissingAndRejectsRepeatedMissingTransition(){
  SerialIssue issue=issue(SerialIssue.Status.EXPECTED);
  when(issues.findByIdAndSubscriptionIdForUpdate(8L,4L)).thenReturn(Optional.of(issue));
  when(issues.save(any(SerialIssue.class))).thenAnswer(invocation->invocation.getArgument(0));

  SerialIssue missing=service.markMissing(4L,8L,"  Supplier did not deliver  ");
  assertEquals(SerialIssue.Status.MISSING,missing.getStatus());
  assertEquals("Supplier did not deliver",missing.getClaimNote());

  assertThrows(IllegalStateException.class,()->service.markMissing(4L,8L,"Duplicate report"));
  verify(issues,times(1)).save(issue);
 }

 @Test void rejectsReceivingAnAlreadyReceivedIssueWithoutSaving(){
  SerialIssue issue=issue(SerialIssue.Status.RECEIVED);
  when(issues.findByIdAndSubscriptionIdForUpdate(4L,4L)).thenReturn(Optional.of(issue));

  assertThrows(IllegalStateException.class,()->service.receiveIssue(4L,4L,LocalDate.of(2027,1,8)));
  verify(issues,never()).save(any(SerialIssue.class));
 }

 @Test void issueLookupIsScopedToTheRequestedSubscription(){
  when(issues.findByIdAndSubscriptionIdForUpdate(8L,99L)).thenReturn(Optional.empty());

  assertThrows(com.example.librarymanagementsystem.exception.ResourceNotFoundException.class,
   ()->service.receiveIssue(99L,8L,LocalDate.of(2027,1,8)));
  verify(issues,never()).save(any(SerialIssue.class));
 }

 @Test void rejectsBlankOrOversizedIssueNumbersBeforeCheckingDuplicates(){
  SerialSubscription subscription=subscription();
  when(subscriptions.findById(4L)).thenReturn(Optional.of(subscription));

  assertThrows(IllegalArgumentException.class,()->service.scheduleIssue(4L,
   new SerialsService.IssueRequest("   ",LocalDate.of(2027,1,1))));
  assertThrows(IllegalArgumentException.class,()->service.scheduleIssue(4L,
   new SerialsService.IssueRequest("X".repeat(81),LocalDate.of(2027,1,1))));
  verify(issues,never()).existsBySubscriptionIdAndIssueNumberIgnoreCase(anyLong(),anyString());
  verify(issues,never()).save(any(SerialIssue.class));
 }

}
