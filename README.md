# Loan Approval REST API

![CI](https://github.com/2307shukla/loan-approval-api/actions/workflows/ci.yml/badge.svg)

Spring Boot API for the life of a loan, built as an integration service for Pega BPM.

**Live demo:** https://loan-approval-api-viia.onrender.com (free instance; the first request can take a minute)

## Features
- Decisions by credit score, amount and income, with officer review
- EMI schedule, repayments, balance and decision history
- JWT security, user and officer roles, rate limiting
- Flyway migrations, tests, Docker and CI

**Stack:** Java 21, Spring Boot, Spring Security, JPA, PostgreSQL (H2 locally)

## Try it
1. Register and log in from Swagger, then click **Authorize**.
2. Create a customer and apply for a loan.
3. View its schedule and balance, then pay with `loanId`.

## Run locally
```bash
export JWT_SECRET="$(openssl rand -base64 48)"
./mvnw spring-boot:run
```
Settings are listed in [.env.example](.env.example).

Credit scores are simulated and no real money moves.

## Author
Abhijeet Shukla · github.com/2307shukla · linkedin.com/in/abhijeet-shukla-as2807
