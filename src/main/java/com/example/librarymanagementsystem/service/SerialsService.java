package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.exception.ResourceNotFoundException;
import com.example.librarymanagementsystem.model.SerialIssue;
import com.example.librarymanagementsystem.model.SerialSubscription;
import com.example.librarymanagementsystem.repository.SerialIssueRepository;
import com.example.librarymanagementsystem.repository.SerialSubscriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional
public class SerialsService {
 private final SerialSubscriptionRepository subscriptionRepository;
 private final SerialIssueRepository issueRepository;
 private AuditService auditService;
 @org.springframework.beans.factory.annotation.Autowired(required=false)
 public void setAuditService(AuditService auditService){this.auditService=auditService;}

 public SerialSubscription createSubscription(SubscriptionRequest request){
  String title=required(request.title(),"Title",200);
  if(request.startDate()==null||request.frequency()==null)throw new IllegalArgumentException("Start date and publication frequency are required.");
  if(request.endDate()!=null&&request.endDate().isBefore(request.startDate()))throw new IllegalArgumentException("Subscription end date cannot be before its start date.");
  String issn=optional(request.issn(),20);
  if(issn!=null&&!issn.matches("\\d{4}-\\d{3}[\\dXx]"))throw new IllegalArgumentException("ISSN must use the NNNN-NNNN format.");
  SerialSubscription subscription=new SerialSubscription();subscription.setTitle(title);subscription.setIssn(issn);subscription.setPublisher(optional(request.publisher(),180));subscription.setSubscriptionReference(optional(request.subscriptionReference(),100));subscription.setStartDate(request.startDate());subscription.setEndDate(request.endDate());subscription.setFrequency(request.frequency());
  return subscriptionRepository.save(subscription);
 }
 public SerialIssue scheduleIssue(Long subscriptionId,IssueRequest request){
  SerialSubscription subscription=subscriptionRepository.findById(subscriptionId).orElseThrow(()->new ResourceNotFoundException("Serial subscription not found."));
  if(!subscription.isActive())throw new IllegalStateException("Cannot schedule an issue for an inactive subscription.");
  String number=required(request.issueNumber(),"Issue number",80);
  if(request.expectedDate()==null)throw new IllegalArgumentException("Expected issue date is required.");
  if(issueRepository.existsBySubscriptionIdAndIssueNumberIgnoreCase(subscriptionId,number))throw new IllegalArgumentException("This issue number is already scheduled for the subscription.");
  SerialIssue issue=new SerialIssue();issue.setSubscription(subscription);issue.setIssueNumber(number);issue.setExpectedDate(request.expectedDate());issue.setStatus(SerialIssue.Status.EXPECTED);
  return issueRepository.save(issue);
 }
 public SerialIssue receiveIssue(Long subscriptionId,Long issueId,LocalDate receivedDate){
  SerialIssue issue=findIssue(subscriptionId,issueId);
  if(issue.getStatus()!=SerialIssue.Status.EXPECTED&&issue.getStatus()!=SerialIssue.Status.MISSING&&issue.getStatus()!=SerialIssue.Status.CLAIMED)throw new IllegalStateException("This issue has already been received.");
  issue.setStatus(SerialIssue.Status.RECEIVED);issue.setReceivedDate(receivedDate==null?LocalDate.now():receivedDate);
  audit("SERIAL_ISSUE_RECEIVED",issue,"status=RECEIVED,receivedDate="+issue.getReceivedDate());
  return issueRepository.save(issue);
 }
 public SerialIssue markMissing(Long subscriptionId,Long issueId,String note){
  SerialIssue issue=findIssue(subscriptionId,issueId);
  if(issue.getStatus()!=SerialIssue.Status.EXPECTED)throw new IllegalStateException("Only expected issues can be marked missing.");
  issue.setStatus(SerialIssue.Status.MISSING);issue.setClaimNote(optional(note,500));
  audit("SERIAL_ISSUE_MISSING",issue,"status=MISSING");
  return issueRepository.save(issue);
 }
 public SerialIssue claimMissingIssue(Long subscriptionId,Long issueId,String claimReference,String note){
  SerialIssue issue=findIssue(subscriptionId,issueId);
  if(issue.getStatus()!=SerialIssue.Status.MISSING)throw new IllegalStateException("Only missing issues can be claimed.");
  issue.setStatus(SerialIssue.Status.CLAIMED);issue.setClaimReference(required(claimReference,"Claim reference",120));issue.setClaimNote(optional(note,500));
  audit("SERIAL_ISSUE_CLAIMED",issue,"status=CLAIMED,reference="+issue.getClaimReference());
  return issueRepository.save(issue);
 }
 private SerialIssue findIssue(Long subscriptionId,Long issueId){return issueRepository.findByIdAndSubscriptionIdForUpdate(issueId,subscriptionId).orElseThrow(()->new ResourceNotFoundException("Serial issue not found."));}
 private void audit(String action,SerialIssue issue,String after){if(auditService!=null)auditService.record(action,"SERIAL_ISSUE",issue.getId(),null,after);}
 private String required(String value,String field,int max){if(value==null||value.isBlank()||value.trim().length()>max)throw new IllegalArgumentException(field+" is required and must be at most "+max+" characters.");return value.trim();}
 private String optional(String value,int max){if(value==null||value.isBlank())return null;if(value.trim().length()>max)throw new IllegalArgumentException("Value must be at most "+max+" characters.");return value.trim();}
 public record SubscriptionRequest(String title,String issn,String publisher,String subscriptionReference,LocalDate startDate,LocalDate endDate,SerialSubscription.Frequency frequency){}
 public record IssueRequest(String issueNumber,LocalDate expectedDate){}
}