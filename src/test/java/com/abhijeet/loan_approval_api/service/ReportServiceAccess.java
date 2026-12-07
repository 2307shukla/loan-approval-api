package com.abhijeet.loan_approval_api.service;

/** Exposes the package-private CSV cell encoder to tests in other packages. */
public final class ReportServiceAccess {
    private ReportServiceAccess() {
    }

    public static String cell(Object value) {
        return ReportService.cell(value);
    }
}
