package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.AcquisitionFund;
import com.example.librarymanagementsystem.model.AcquisitionOrder;
import com.example.librarymanagementsystem.model.AcquisitionSupplier;
import com.example.librarymanagementsystem.service.AcquisitionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/acquisitions")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','LIBRARIAN')")
public class AcquisitionController {
 private final AcquisitionService service;
 @PostMapping("/suppliers") @ResponseStatus(HttpStatus.CREATED)
 public AcquisitionSupplier createSupplier(@Valid @RequestBody AcquisitionService.SupplierRequest request){return service.createSupplier(request);}
 @PostMapping("/funds") @ResponseStatus(HttpStatus.CREATED)
 public AcquisitionFund createFund(@Valid @RequestBody AcquisitionService.FundRequest request){return service.createFund(request);}
 @PostMapping("/orders") @ResponseStatus(HttpStatus.CREATED)
 public AcquisitionOrder createOrder(@Valid @RequestBody AcquisitionService.OrderRequest request,Authentication authentication){return service.createOrder(request,authentication.getName());}
 @PostMapping("/orders/{orderId}/approve")
 public AcquisitionOrder approve(@PathVariable Long orderId,Authentication authentication){return service.approveOrder(orderId,authentication.getName());}
 @PostMapping("/orders/{orderId}/lines/{lineId}/receive")
 public AcquisitionOrder receive(@PathVariable Long orderId,@PathVariable Long lineId,@RequestParam int quantity,Authentication authentication){return service.receiveLine(orderId,lineId,quantity,authentication.getName());}
}