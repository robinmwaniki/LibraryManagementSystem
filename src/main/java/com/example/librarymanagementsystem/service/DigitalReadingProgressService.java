package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.DigitalReadingProgress;
import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.DigitalReadingProgressRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class DigitalReadingProgressService {
    private final LibraryUserService users;
    private final DigitalTitleService titles;
    private final DigitalReadingProgressRepository progress;

    @Transactional(readOnly = true)
    public int getPage(String username, Long titleId) {
        Member member = users.requireActiveMemberForUsername(username);
        requireEligibleTitle(titleId);
        return progress.findByMemberIdAndDigitalTitleId(member.getId(), titleId)
                .map(DigitalReadingProgress::getPageNumber).orElse(1);
    }

    public int savePage(String username, Long titleId, int page) {
        if (page < 1) throw new IllegalArgumentException("Page number must be positive.");
        Member member = users.requireActiveMemberForUsername(username);
        DigitalTitle title = requireEligibleTitle(titleId);
        DigitalReadingProgress entry = progress.findByMemberIdAndDigitalTitleId(member.getId(), titleId)
                .orElseGet(DigitalReadingProgress::new);
        entry.setMember(member);
        entry.setDigitalTitle(title);
        entry.setPageNumber(page);
        return progress.save(entry).getPageNumber();
    }

    private DigitalTitle requireEligibleTitle(Long titleId) {
        DigitalTitle title = titles.getActive(titleId);
        // Licensed and library-owned titles require a loan/access policy before use.
        if (title.getFormat() == DigitalTitle.Format.EXTERNAL_LINK ||
                (title.getRightsStatus() != DigitalTitle.RightsStatus.PUBLIC_DOMAIN &&
                 title.getRightsStatus() != DigitalTitle.RightsStatus.OPEN_ACCESS)) {
            throw new IllegalStateException("Reading progress is unavailable for this title.");
        }
        return title;
    }
}
