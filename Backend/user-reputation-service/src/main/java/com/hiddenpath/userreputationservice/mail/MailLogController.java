package com.hiddenpath.userreputationservice.mail;

import com.hiddenpath.userreputationservice.dto.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin: history of the emails sent (or failed) by user-reputation. */
@RestController
@RequestMapping("/api/admin/mails")
@RequiredArgsConstructor
@PreAuthorize("hasRole('admin')")
public class MailLogController {

    private final MailLogRepository mailLogs;

    @GetMapping
    public PageResponse<MailLogResponse> list(
            @RequestParam(required = false) MailStatus status,
            @RequestParam(required = false) String recipient,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        boolean byRecipient = recipient != null && !recipient.isBlank();
        Page<MailLog> page;
        if (status != null && byRecipient) {
            page = mailLogs.findByStatusAndRecipientContainingIgnoreCase(status, recipient.strip(), pageable);
        } else if (status != null) {
            page = mailLogs.findByStatus(status, pageable);
        } else if (byRecipient) {
            page = mailLogs.findByRecipientContainingIgnoreCase(recipient.strip(), pageable);
        } else {
            page = mailLogs.findAll(pageable);
        }
        return PageResponse.from(page.map(MailLogResponse::from));
    }
}
