# Loan Approval System

[![CI](https://github.com/2307shukla/loan-approval-api/actions/workflows/ci.yml/badge.svg)](https://github.com/2307shukla/loan-approval-api/actions/workflows/ci.yml)

A loan's full life, from application to final repayment: instant decisions, officer review, EMI schedules and an audit trail.

### [▶ Try the live demo](https://loan-approval-api-viia.onrender.com/) &nbsp;·&nbsp; [API docs](https://loan-approval-api-viia.onrender.com/swagger-ui.html) &nbsp;·&nbsp; [Architecture](docs/ARCHITECTURE.md)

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
- **Decisioning:** credit score, amount and affordability rules
- **Security:** JWT, roles, per-user data isolation, rate limiting
- **Correct money:** exact decimals; payments can never exceed the balance
- **Quality:** JUnit and Mockito tests, 80% coverage enforced in CI, PostgreSQL startup check

**Built with** Java 21 · Spring Boot · Spring Security · JPA · Flyway · PostgreSQL / H2 · Docker · GitHub Actions

## Run it
```bash
export JWT_SECRET="$(openssl rand -base64 48)"
./mvnw spring-boot:run     # http://localhost:8080
```
Other settings: [.env.example](.env.example). Credit scores are simulated; no real money moves.

**Abhijeet Shukla** · Pega CSSA · [GitHub](https://github.com/2307shukla) · [LinkedIn](https://linkedin.com/in/abhijeet-shukla-as2807)
