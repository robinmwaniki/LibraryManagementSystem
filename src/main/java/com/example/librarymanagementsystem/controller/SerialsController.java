package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.SerialIssue;
import com.example.librarymanagementsystem.model.SerialSubscription;
import com.example.librarymanagementsystem.repository.SerialIssueRepository;
import com.example.librarymanagementsystem.service.SerialsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/serials")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','LIBRARIAN')")
public class SerialsController {
 private final SerialsService service;
 private final SerialIssueRepository issueRepository;
 @PostMapping("/subscriptions") @ResponseStatus(HttpStatus.CREATED)
 public SerialSubscription createSubscription(@RequestBody SerialsService.SubscriptionRequest request){return service.createSubscription(request);}
 @PostMapping("/subscriptions/{subscriptionId}/issues") @ResponseStatus(HttpStatus.CREATED)
 public SerialIssue scheduleIssue(@PathVariable Long subscriptionId,@RequestBody SerialsService.IssueRequest request){return service.scheduleIssue(subscriptionId,request);}
 @GetMapping("/subscriptions/{subscriptionId}/issues")
 public List<SerialIssue> issues(@PathVariable Long subscriptionId){return issueRepository.findBySubscriptionIdOrderByExpectedDateAscIdAsc(subscriptionId);}
 @PostMapping("/subscriptions/{subscriptionId}/issues/{issueId}/receive")
 public SerialIssue receive(@PathVariable Long subscriptionId,@PathVariable Long issueId,@RequestParam(required=false) LocalDate receivedDate){return service.receiveIssue(subscriptionId,issueId,receivedDate);}
 @PostMapping("/subscriptions/{subscriptionId}/issues/{issueId}/missing")
 public SerialIssue missing(@PathVariable Long subscriptionId,@PathVariable Long issueId,@RequestParam(required=false) String note){return service.markMissing(subscriptionId,issueId,note);}
 @PostMapping("/subscriptions/{subscriptionId}/issues/{issueId}/claim")
 public SerialIssue claim(@PathVariable Long subscriptionId,@PathVariable Long issueId,@RequestParam String reference,@RequestParam(required=false) String note){return service.claimMissingIssue(subscriptionId,issueId,reference,note);}
}