package com.abhijeet.loan_approval_api.config;

import com.abhijeet.loan_approval_api.entity.AuditEvent;
import com.abhijeet.loan_approval_api.repository.AuditEventRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/** Records every state-changing API call (who, what, outcome) in the audit table. Reads are not logged. */
@Component
public class AuditInterceptor implements HandlerInterceptor {

    private final AuditEventRepository audit;

    public AuditInterceptor(AuditEventRepository audit) {
        this.audit = audit;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
                                Exception ex) {
        String method = request.getMethod();
        if ("GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method)) {
            return;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String actor = auth == null || !auth.isAuthenticated() ? "anonymous" : auth.getName();
        String path = request.getRequestURI();
        audit.save(new AuditEvent(actor, method, path.length() > 255 ? path.substring(0, 255) : path,
            response.getStatus(), MDC.get("requestId")));
    }
}
