# Architecture

## Components

```mermaid
flowchart TB
    browser["Web page and Swagger UI"]
    pega["Pega BPM connector"]

    subgraph app["Spring Boot application (Docker, Render)"]
        direction TB
        filters["Filters: request ID, rate limit, JWT, roles"]
        controllers["REST controllers"]
        services["Services: loan, customer, payment, dispute, credit score"]
        rules["Rules: access, decision engine, EMI calculator"]
        repos["Spring Data JPA repositories"]
        flyway["Flyway migrations (at startup)"]
    end

    db[("PostgreSQL, or in-memory H2 by default")]

    browser --> filters
    pega --> filters
    filters --> controllers --> services
    services --> rules
    services --> repos --> db
    flyway --> db
```

## Delivery

```mermaid
flowchart LR
    push["Push or merge to main"] --> ci["GitHub Actions: tests and coverage, Docker build, PostgreSQL startup"]
    push --> render["Render builds the Docker image and deploys"]
```

## Loan approval flow

```mermaid
sequenceDiagram
    actor User
    participant API as Filters and LoanController
    participant Loan as LoanService
    participant Access as AccessService
    participant Rules as DecisionEngine
    participant DB as Database
    actor Officer

    User->>API: POST /api/loan/apply with token
    API->>API: rate limit and verify token
    API->>Loan: applyLoan
    Loan->>Loan: validate amount, tenure and income
    Loan->>Access: requireCustomer
    Access->>DB: find customer
    Access-->>Loan: customer, or 404 if not the caller's
    Loan->>Loan: simulated credit score
    Loan->>Rules: decide(score, amount)
    Rules-->>Loan: APPROVED, PENDING or REJECTED
    opt monthly income given and not rejected
        Loan->>DB: open instalments
        Loan->>Rules: affordable(instalments, income)
        Rules-->>Loan: no means REJECTED
    end
    Loan->>DB: save loan and history entry
    Loan-->>User: decision, reason, rate and instalment

    opt decision is PENDING
        Officer->>API: PUT /api/loan/{id}/review
        API->>API: require officer role
        API->>Loan: review
        Loan->>DB: update only if still PENDING
        alt updated
            Loan->>DB: add history entry
            Loan-->>Officer: reviewed loan
        else already reviewed
            Loan-->>Officer: 409 Conflict
        end
    end
```
