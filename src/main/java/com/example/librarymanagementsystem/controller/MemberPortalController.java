package com.example.librarymanagementsystem.controller;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.BorrowingRepository;
import com.example.librarymanagementsystem.service.BorrowingService;
import com.example.librarymanagementsystem.service.FineLedgerService;
import com.example.librarymanagementsystem.service.LibraryUserService;
import com.example.librarymanagementsystem.service.MemberService;
import com.example.librarymanagementsystem.service.ReservationService;
import com.example.librarymanagementsystem.service.OverdueReminderService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
@Controller @RequestMapping("/member") @RequiredArgsConstructor
public class MemberPortalController {
 private static final int MAX_MEMBER_PAGE = 10_000;
 private final LibraryUserService users; private final MemberService memberService; private final BorrowingRepository borrowings;
 private final BorrowingService borrowingService; private final ReservationService reservations; private final FineLedgerService fines; private final OverdueReminderService reminders;
 @GetMapping({"","/dashboard"}) public String dashboard(Authentication auth, Model model) {
  Member m=current(auth);
  var activeLoans=borrowingService.searchMemberHistory(m.getId(),
          com.example.librarymanagementsystem.model.BorrowingRecord.BorrowStatus.BORROWED, null, null,
          PageRequest.of(0, 5, Sort.by(Sort.Direction.ASC, "dueDate").and(Sort.by(Sort.Direction.DESC, "id"))));
  model.addAttribute("member",m);
  model.addAttribute("activeLoans",activeLoans);
  model.addAttribute("activeLoanCount",borrowings.countActiveBorrowingsByMemberId(m.getId()));
  model.addAttribute("reservations",reservations.getMemberReservations(m.getId(), PageRequest.of(0, 5)));
  model.addAttribute("reservationCount",reservations.countMemberReservations(m.getId()));
  model.addAttribute("unreadNotificationCount",reminders.getMemberUnreadCount(m));
  model.addAttribute("outstandingBalance",fines.outstandingForMember(m.getId()));
  model.addAttribute("finePayments",fines.paymentHistoryForMember(m.getId(),
          PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "paidAt").and(Sort.by(Sort.Direction.DESC, "id")))));
  model.addAttribute("fineAdjustments",fines.adjustmentHistoryForMember(m.getId(),
          PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "adjustedAt").and(Sort.by(Sort.Direction.DESC, "id")))));
  return "member/dashboard";
 }
 @GetMapping("/notifications")
 public String notifications(Authentication auth, Model model,
                              @RequestParam(defaultValue = "0") int page) {
  Member m = current(auth);
  model.addAttribute("member", m);
  model.addAttribute("notifications", reminders.getMemberNotifications(m,
          org.springframework.data.domain.PageRequest.of(boundedMemberPage(page), 20)));
  model.addAttribute("unreadNotificationCount", reminders.getMemberUnreadCount(m));
  return "member/notifications";
 }
 @PostMapping("/notifications/{id}/read")
 public String markNotificationRead(@PathVariable Long id, Authentication auth, RedirectAttributes ra) {
  try { reminders.markMemberNotificationAsRead(id, current(auth)); }
  catch (RuntimeException ex) { ra.addFlashAttribute("error", ex.getMessage()); }
  return "redirect:/member/notifications";
 }
 @GetMapping("/loans") public String loans(Authentication auth, Model model,
                            @RequestParam(defaultValue = "0") int page) {
  Member m=current(auth);
  model.addAttribute("member",m);
  model.addAttribute("loans",borrowingService.searchMemberHistory(m.getId(), null, null, null,
          PageRequest.of(boundedMemberPage(page), 20,
                  Sort.by(Sort.Direction.DESC, "borrowDate").and(Sort.by(Sort.Direction.DESC, "id")))));
  model.addAttribute("outstandingBalance",fines.outstandingForMember(m.getId()));
  model.addAttribute("finePayments",fines.paymentHistoryForMember(m.getId(),
          PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "paidAt").and(Sort.by(Sort.Direction.DESC, "id")))));
  model.addAttribute("fineAdjustments",fines.adjustmentHistoryForMember(m.getId(),
          PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "adjustedAt").and(Sort.by(Sort.Direction.DESC, "id")))));
  return "member/loans";
 }
 @GetMapping("/reservations") public String reservationList(Authentication auth,Model model) {
  Member m=current(auth); model.addAttribute("member",m); model.addAttribute("reservations",reservations.getMemberReservations(m.getId())); return "member/reservations";
 }
 @PostMapping("/reservations") public String reserve(@RequestParam Long bookId,Authentication auth,RedirectAttributes ra) {
  try { reservations.reserveBook(bookId,current(auth).getId()); ra.addFlashAttribute("success","Reservation request recorded."); }
  catch(RuntimeException ex){ra.addFlashAttribute("error",ex.getMessage());} return "redirect:/member/reservations";
 }
 @PostMapping("/reservations/{id}/cancel") public String cancel(@PathVariable Long id,Authentication auth,RedirectAttributes ra) {
  try { reservations.cancelReservation(id,current(auth).getId()); ra.addFlashAttribute("success","Reservation cancelled."); }
  catch(RuntimeException ex){ra.addFlashAttribute("error",ex.getMessage());} return "redirect:/member/reservations";
 }
 @PostMapping("/loans/{id}/renew") public String renew(@PathVariable Long id,Authentication auth,RedirectAttributes ra) {
  try { borrowingService.renewBookForMember(id,current(auth).getId()); ra.addFlashAttribute("success","Loan renewed."); }
  catch(RuntimeException ex){ra.addFlashAttribute("error",ex.getMessage());} return "redirect:/member/loans";
 }
 @PostMapping("/preferences")
 public String preferences(@RequestParam(defaultValue = "false") boolean emailRemindersEnabled,
                           @RequestParam(defaultValue = "false") boolean inAppNotificationsEnabled,
                           @RequestParam(defaultValue = "false") boolean smsRemindersEnabled,
                           Authentication auth, RedirectAttributes ra) {
  try {
   Member member = current(auth);
   memberService.updateNotificationPreferences(member.getId(), emailRemindersEnabled,
           inAppNotificationsEnabled, smsRemindersEnabled);
   ra.addFlashAttribute("success", "Notification preferences saved.");
  } catch (RuntimeException ex) { ra.addFlashAttribute("error", ex.getMessage()); }
  return "redirect:/member/dashboard";
 }
 @PostMapping("/password") public String password(@RequestParam String currentPassword,@RequestParam String newPassword,Authentication auth,RedirectAttributes ra) {
  try {users.changeMemberPassword(auth.getName(),currentPassword,newPassword);ra.addFlashAttribute("success","Password updated.");}
  catch(RuntimeException ex){ra.addFlashAttribute("error",ex.getMessage());} return "redirect:/member/dashboard";
 }
 private int boundedMemberPage(int page) { return Math.max(0, Math.min(page, MAX_MEMBER_PAGE)); }
 private Member current(Authentication auth){return users.requireActiveMemberForUsername(auth.getName());}
}