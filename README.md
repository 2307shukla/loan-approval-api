# Loan Approval System

[![CI](https://github.com/2307shukla/loan-approval-api/actions/workflows/ci.yml/badge.svg)](https://github.com/2307shukla/loan-approval-api/actions/workflows/ci.yml)

A loan's full life, from application to final repayment: instant decisions, officer review, EMI schedules and an audit trail.

### [▶ Try the live demo](https://loan-approval-api-viia.onrender.com/) &nbsp;·&nbsp; [Officer dashboard](https://loan-approval-api-viia.onrender.com/admin.html) &nbsp;·&nbsp; [API docs](https://loan-approval-api-viia.onrender.com/swagger-ui.html) &nbsp;·&nbsp; [Architecture](docs/ARCHITECTURE.md)

*Free hosting: the first load can take a minute.*

```mermaid
flowchart LR
    A[Apply] --> B{Score, amount, income}
    B -->|within limits| C[Approved]
    B -->|large amount| D[Officer review]
    B -->|too risky| E[Rejected]
    D --> C
    D --> E
    C --> F[EMI schedule and repayments]
```

## Highlights
- **Decisioning:** credit score, amount and affordability rules, with an eligibility checker
- **Risk assessment:** 0-100 risk score and LOW / MEDIUM / HIGH grade, with the factors behind it
- **Fraud detection:** velocity, duplicate, income-mismatch and shared-document checks hold a loan for review
- **Document verification:** KYC upload with content-type and SHA-256 checks, then officer approval
- **Repayments:** EMI calculator, month-by-month schedule, balances; payments can never exceed what is owed
- **Officer dashboard:** analytics, review queue, audit trail and CSV reports
- **Notifications and audit:** in-app alerts for every decision; every state-changing call is audited
- **Platform:** JWT and roles, per-user data isolation, rate limiting, request IDs, Caffeine caching
- **Quality:** 60+ JUnit and Mockito tests, 80% coverage enforced in CI, Docker image

**Built with** Java 21 · Spring Boot · Spring Security · JPA · Flyway · Caffeine · PostgreSQL / H2 · Docker · GitHub Actions

## Run it
```bash
export JWT_SECRET="$(openssl rand -base64 48)"
./mvnw spring-boot:run     # http://localhost:8080
```
Other settings: [.env.example](.env.example). Credit scores are simulated; no real money moves.

**Abhijeet Shukla** · Pega CSSA · [GitHub](https://github.com/2307shukla) · [LinkedIn](https://linkedin.com/in/abhijeet-shukla-as2807)
