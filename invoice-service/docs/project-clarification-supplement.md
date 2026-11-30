# Enterprise Invoice Management System
## Project Clarification Supplement

**Status:** Discussion draft — business and architecture decisions are not yet approved  
**Primary focus:** Invoice Management and its end-to-end Accounts Payable lifecycle  
**Audience:** Business Analyst, Product Owner, Procurement, Accounts Payable, Finance, Solution Architect, Development, QA, Security, and Operations

> This supplement is a decision aid, not an approved functional specification. Questions marked **P1** block safe implementation of the affected behavior. Sample values, messages, tolerances, API shapes, events, and service boundaries below are proposals unless identified as current implementation facts. Obtain named-owner decisions before treating proposals as requirements.

## Current implementation baseline

The current `invoice-service` is an initial CRUD-style Spring Boot service, not the complete enterprise lifecycle described in this document:

- `POST /invoice` accepts invoice number, name, optional description, amount, PO ID, and supplier ID. The DTO requires invoice number/name/amount/PO ID/supplier ID; amount must be at least `0.01`; IDs must be positive.
- `GET /invoice?poId={poId}&supplierId={supplierId}` lists matching invoices.
- `GET /invoice/{invoiceId}` returns one invoice by its database ID.
- The database entity is a single `invoices` row with a generated ID and a globally unique invoice number. The service checks that invoice number before save.
- The response mapper currently sets `status` to the constant `CREATED`; lifecycle state is not persisted.
- The current model does not include invoice lines, dates, currency, tax breakdown, goods receipts, workflow, payment, credit/debit notes, or audit history.
- Duplicate invoice and not-found errors have structured handling; broader domain, integration, and operational error behavior is not yet implemented.

Therefore, endpoint examples and target design in later sections are **proposed** and should not be confused with available functionality. In particular, uniqueness scope, lifecycle states, validation tolerances, and approval/payment rules remain decisions.

## 1. Project Overview

### Objective and business problem

Provide a controlled, traceable Accounts Payable process from supplier invoice intake through validation, matching, approval, payment, and reconciliation. The system should reduce duplicate or incorrect payments, shorten invoice cycle time, make exceptions visible to the right teams, and preserve evidence for financial control and audit.

### Scope

Business capabilities in scope are supplier, purchase requisition, purchase order, goods receipt, invoice, invoice validation, two-/three-way matching, approval workflow, credit/debit notes, payment processing, notifications, audit, and exception management. Invoice Management is the initial vertical slice and depends on authoritative supplier, PO, receipt, identity, and payment capabilities.

### Stakeholders

| Stakeholder | Decisions / responsibilities |
| --- | --- |
| AP operations | Invoice intake channels, work queues, exception handling, operational SLAs |
| Procurement / PO owner | PO policy, tolerances, closure, change orders, receiving rules |
| Receiving / warehouse | Receipt events, returns, receipt reversals, quantity evidence |
| Supplier management | Supplier identity, status, tax/payment details, onboarding and blocks |
| Finance / controller | Accounting periods, tax, currency, approval policy, payment controls |
| Business unit / cost-center owner | Delegation, budget authority, coding, approval thresholds |
| Product Owner / BA | Prioritization, acceptance criteria, policy decisions and sign-off |
| Architecture / platform | Service ownership, integration contracts, resilience and deployment |
| Security / compliance / audit | Access model, retention, privacy, regulatory evidence |
| QA / SRE / support | Test evidence, monitoring, recovery, runbooks and operational acceptance |

### System boundaries

The invoice platform should own invoice records and invoice lifecycle decisions. It should not become the source of truth for supplier master data, PO commitments, receipt quantities, identity, or bank settlement unless the business explicitly chooses a consolidated system. ERP/accounting, tax, bank, and document-management systems are external boundaries to confirm. Determine whether the platform posts approved invoices/payments to an ERP or replaces an existing AP module.

## 2. Business Requirements Clarifications

| Topic | Clarification required (business reason) | Technical consequence |
| --- | --- | --- |
| Invoice processing rules | Are invoices entered by suppliers, imported from ERP/EDI/OCR, or keyed by AP? Can a draft be saved incomplete? | Separate draft creation from submission; define channel-specific validation, provenance, and API identities. |
| Supplier rules | Which supplier identifiers are authoritative? Can a supplier have multiple legal entities/sites? What does inactive, blocked, or pending mean for an existing invoice? | Store external supplier reference and legal entity; verify supplier status at submission and payment, not just at initial capture. |
| PO rules | Is a PO mandatory for all invoices? Which spend categories permit non-PO invoices? Are blanket/service POs supported? | Model PO and non-PO paths separately; define required coding and approval for non-PO spend. |
| Receipt rules | Which categories require goods receipt? Are service-entry sheets equivalent? Can receipts be reversed or returned? | Use receipt references and immutable receipt/reversal events; define matching by item, unit, and cumulative quantity. |
| Approvals | What authority matrix applies by amount, cost center, entity, category, risk, and invoice exception? Who can override a match? | Versioned policy/routing rules, separation of duties, approval snapshots, and immutable decisions. |
| Payment terms | Which source wins when supplier master, PO, and invoice terms disagree? When does the clock start? | Store source and effective terms; derive due date consistently; preserve recalculation history. |
| Tax | Which countries and tax regimes apply? Is tax calculated by supplier, line, jurisdiction, or tax engine? Who owns rounding? | Country-specific tax configuration and line tax detail; never rely on a single total-rate field for global AP. |
| Currency | Which currencies are supported? Which exchange-rate source/date is used for accounting and tolerance comparisons? | Store transaction and functional currency separately with rate, source, and timestamp. |
| Lifecycle | Which states are externally visible? Can validated invoices be edited? What happens on withdrawal, cancellation, or resubmission? | Persist state, transitions, version, actor, timestamps, and reasons; enforce state transition rules. |
| Business unit / legal entity | Can an invoice cover multiple entities or cost centers? Is tenant isolation required? | Include entity/tenant key in uniqueness, access checks, indexes, and every query. |
| Retention | How long must invoice documents, decisions, and payment evidence be retained? | Retention and deletion controls, legal hold, archival, and audit storage design. |
| Cutover | Are open invoices migrated? How are existing IDs, duplicate keys, approval history, and payment state mapped? | Migration and reconciliation plan; import must be idempotent and preserve source identity. |

## 3. Functional Clarifications

The requirements below are a feature inventory for decision-making. “Expected behavior” is a proposed baseline, not a confirmed rule.

| Feature | Requirement and business purpose | Clarification required | Proposed behavior / scenarios | Dependencies |
| --- | --- | --- | --- | --- |
| Supplier management | Identify the legal payee and prevent payment to an invalid supplier. | Authoritative supplier ID, legal entities, supplier sites, status, tax and bank verification, duplicate supplier policy? | Resolve against Supplier Service; block submission/payment for prohibited status and show a non-sensitive reason. | Supplier Service, identity, tax/bank validation |
| PO management | Establish approved commercial commitment. | PO states, amendments, partial billing, service POs, blanket POs, multi-entity POs? | Read current and historical PO version; invoice references exact PO and optionally PO lines. | Procurement / PO Service |
| Requisition | Preserve request/budget approval lineage. | Does invoice need requisition reference? Is it available through PO? | Prefer PO as invoice validation reference; retain requisition association through PO where available. | Requisition and PO |
| Goods receipt | Confirm received goods or accepted services. | Required for which categories? Receipt reversals/returns? | Match cumulative invoice quantities against eligible receipt quantity, excluding reversed/returned amounts by policy. | Receipt Service |
| Invoice capture | Record supplier's claim and supporting document. | Channels, file formats, draft rules, OCR confidence, submitter identity, multiple attachments? | Store source channel, external document reference, immutable original, and normalized header/lines. | Portal, document store, OCR/EDI adapters |
| Invoice submission | Declare invoice complete for processing. | Who can submit? Can supplier amend after submit? How are retries deduplicated? | Validate minimum required data, assign a durable invoice ID, capture submission event, return current status. | Auth, idempotency, validation |
| Validation | Detect invalid master data and inconsistent amounts before approval. | Blocking versus warning rules, policy version, timing, manual override? | Record each check, outcome, rule version, timestamp, and actionable reason. Blocking failures stop progression; warnings follow approved policy. | Supplier, PO, tax, currency |
| Matching | Prevent payment beyond PO/receipt authorization. | Two-way vs three-way eligibility, tolerances, line mapping, aggregate matching? | Run configurable policy and retain line-level evidence; failed match routes to exception/hold rather than silently approving. | PO, receipt, matching rules |
| Duplicate detection | Avoid duplicate liabilities and payments. | Uniqueness scope and fuzzy match inputs; behavior on suspected duplicate? | Exact key conflict blocks; fuzzy matches create review exception unless policy says block. | Invoice store, supplier master, search |
| Approval | Ensure authorized review and separation of duties. | Routing, thresholds, sequential/parallel, substitute approvers, SLA/escalation? | Snapshot applied policy and approver assignments; prohibit self-approval where required. | Approval Service, org/cost center |
| Rejection / resubmission | Correct inaccurate invoices with preserved evidence. | Is rejected invoice editable? New version or new invoice? How to retain prior decisions? | Preserve original submission and rejection reason; create controlled new revision and rerun checks. | Lifecycle, audit, documents |
| Exception management | Resolve non-happy-path invoices without losing ownership. | Queue owner, reason taxonomy, SLA, retry limits, override authority? | One active exception case per actionable failure category; assign owner, due time, and resolution evidence. | Workflow, notifications, audit |
| Payment | Settle only approved and due invoices. | Payment rails, payment run ownership, partial payment, withholding, bank return, ERP posting? | Payment Service/ERP owns settlement; invoice service tracks payment references and status from authoritative event. | Payment Service, ERP, bank |
| Cancellation | Stop an invoice before settlement while preserving history. | Who can cancel and at what point? What if payment is initiated or posted? | Permit cancellation only through allowed states; after settlement use reversal/credit process, not destructive delete. | Lifecycle, payment, audit |
| Credit/debit notes | Adjust a prior invoice without rewriting history. | Linkage, tax, PO/receipt effects, approval/payment offset rules? | Represent as separate document type referencing original invoice; apply signed adjustment per finance policy. | Tax, matching, approval, payment |
| Notifications | Prompt actors to act and report outcomes. | Channels, templates, localization, retry/opt-out, sensitive content? | Send event-driven notifications with links and no financial/bank details in email by default. | Notification Service, identity |
| Audit | Establish who did what, when, and why. | Immutable storage, retention, export, legal hold, audit access? | Append actor/action/before-after reference/correlation ID; restrict access and protect from ordinary updates. | Identity, audit store |

## 4. Invoice Lifecycle Clarifications

### Proposed state model

Do not treat the sample states as settled until Finance/AP approves the lifecycle, allowed actors, and accounting meaning.

| State | Classification | Meaning / entry condition | Typical next state(s) |
| --- | --- | --- | --- |
| `DRAFT` | Optional, non-terminal | Incomplete or unsubmitted capture; not eligible for payment. | `SUBMITTED`, `CANCELLED` |
| `SUBMITTED` | Mandatory candidate | Submitter attests invoice is ready for processing; immutable submission snapshot created. | `VALIDATING`, `CANCELLED` |
| `VALIDATING` | Operational | Validation and supplier/PO/receipt lookups are running. | `VALIDATED`, `VALIDATION_FAILED`, `ON_HOLD` |
| `VALIDATION_FAILED` | Recoverable exception | A blocking rule failed; invoice cannot progress until corrected or formally overridden. | `SUBMITTED`, `CANCELLED`, possibly `ON_HOLD` |
| `VALIDATED` | Proposed intermediate | Required validation checks passed; matching/approval remains. | `MATCHING`, `PENDING_APPROVAL`, `ON_HOLD` |
| `MATCHING` | Operational | Applicable two-/three-way checks are running. | `MATCHED`, `MATCH_FAILED`, `ON_HOLD` |
| `MATCHED` | Proposed intermediate | Matching policy passed within approved tolerance. | `PENDING_APPROVAL`, `ON_HOLD` |
| `MATCH_FAILED` | Recoverable exception | PO/receipt/price/quantity discrepancy requires resolution or authorized override. | `MATCHING`, `ON_HOLD`, `CANCELLED` |
| `PENDING_APPROVAL` | Mandatory for controlled spend | Approval tasks are assigned. | `APPROVED`, `REJECTED`, `ON_HOLD` |
| `APPROVED` | Non-terminal | Authorized approval completed; not necessarily payable until due/posted. | `PENDING_PAYMENT`, `CANCELLED` only under policy |
| `PENDING_PAYMENT` | Non-terminal | Payment is eligible or submitted to payment run. | `PAYMENT_PROCESSING`, `PAID`, `PAYMENT_FAILED`, `ON_HOLD` |
| `PAYMENT_PROCESSING` | Operational | Payment instruction is in-flight; prevent duplicate payment instructions. | `PAID`, `PAYMENT_FAILED`, `ON_HOLD` |
| `PAYMENT_FAILED` | Recoverable exception | Payment attempt failed or was returned. | `PENDING_PAYMENT`, `ON_HOLD`, potentially `CANCELLED` |
| `PAID` | Terminal for invoice workflow | Full liability settled. Corrections use reversal/credit/debit processes. | No ordinary forward transition |
| `REJECTED` | Terminal for submitted version; resubmission policy required | Authorized reviewer rejected with reason. | New revision as `DRAFT`/`SUBMITTED`, or terminal close |
| `ON_HOLD` | Non-terminal overlay or state (decision required) | Processing paused for a defined reason/owner. | Prior eligible state after hold release, `CANCELLED` |
| `CANCELLED` | Terminal before settlement (candidate) | Invoice withdrawn/voided with reason and actor. | No ordinary forward transition |

### Decisions needed

1. Is `MATCHED` a persisted state, or an outcome attached to validation?
2. Is `ON_HOLD` an exclusive state or a hold flag that preserves the prior state?
3. Does `REJECTED` close the invoice permanently, or create a new revision linked to the rejected version?
4. Can a partially paid invoice be `PARTIALLY_PAID`? How is balance due represented?
5. Are `VALIDATION_FAILED` and `MATCH_FAILED` statuses or exception outcomes while state remains `ON_HOLD`?
6. Which states are visible to suppliers versus internal users?
7. Is `APPROVED` sufficient for payment, or are posting, due date, tax, budget, or payment-run gates required?
8. Who can cancel and which transitions require a reason and dual control?

### Transition controls

Each transition should be an explicit command with current-state validation, actor authorization, required reason/metadata, optimistic version check, audit record, and an event emitted only after commit. Reject invalid transitions with a stable conflict response (proposed `409`), not an implicit state overwrite. State transitions should be replay-safe and must not emit duplicate business events on client retry.

## 5. Invoice Validation Clarifications

Illustrative messages below are API-facing examples. The BA must approve user wording, localization, error codes, and whether a failure blocks processing. “Stop” means prevent progression to the next controlled stage; it does not mean discard the invoice.

| Check | Rule / proposed logic | Failure scenario and example message | Processing |
| --- | --- | --- | --- |
| Required header | Supplier, invoice number/date, currency, amount, entity, and required PO/lines present. Current DTO only requires number/name/amount/PO ID/supplier ID. | Missing date: `Invoice date is required.` | Stop submission; allow draft save if drafts are approved. |
| Invoice number | Normalize per approved policy; key uniqueness by legal entity + supplier + normalized number + document type (scope is open). Current DB uniqueness is globally by invoice number. | `An invoice with this supplier invoice number already exists.` | Exact duplicate stops; suspected duplicate review is open. |
| Supplier exists | Supplier ID resolves to authoritative active supplier/site. | `Supplier was not found or is unavailable.` | Stop. Avoid disclosing whether a sensitive supplier record exists to unauthorized caller. |
| Supplier status | Status and payment block allow invoice processing at the relevant point. | `Supplier is blocked from invoice processing.` | Stop or hold per status policy; verify again before payment. |
| Entity/site | Supplier site and invoice legal entity are compatible. | `Supplier site is not valid for the selected legal entity.` | Stop. |
| PO exists / ownership | PO exists, belongs to supplier/entity, and is visible to invoice tenant. | `Purchase order is not valid for this supplier and entity.` | Stop; no cross-tenant detail leakage. |
| PO status | PO is open/released or has an explicitly allowed invoicing-closed state. | `Purchase order is closed for invoicing.` | Stop or exception review; define whether final invoices can use closed PO. |
| PO balance | Cumulative invoices do not exceed approved line/header amount after credit, tax, freight, and tolerance policy. | `Invoice exceeds the remaining purchase order balance.` | Stop or route to exception; never silently increase PO value. |
| Invoice amount | Amount is positive and reconciles to lines + taxes + charges − discounts/credits under rounding policy. | `Invoice total does not equal the sum of its lines and taxes.` | Stop. Current DTO enforces amount > 0.01; negative notes require a distinct model/policy. |
| Currency | Invoice currency is supported and consistent with PO/entity rules. | `Invoice currency does not match the purchase order currency.` | Stop or exception; FX conversion is not implied. |
| Invoice date | Not implausibly future-dated; accounting period accepts the date. Define timezone and permitted backdating. | `Invoice date is outside the permitted accounting period.` | Stop or finance exception. |
| Due date / terms | Due date follows approved terms and calendar rules; define precedence when invoice and supplier terms differ. | `Due date is inconsistent with the applicable payment terms.` | Warning or stop per Finance; do not infer term source. |
| Tax | Tax code, taxable base, rate, jurisdiction, registration, and rounding reconcile to supported rules. | `Tax amount could not be validated for this invoice.` | Stop for statutory mismatch; manual tax exception may be permitted. |
| Duplicate detection | Exact database key plus configurable fuzzy signals (supplier, number, date, amount, currency, document hash). | `A similar invoice is already under review.` | Exact duplicate stops; fuzzy match routes to manual review; avoid false-positive auto-rejection. |
| Line items | Each line has valid description, quantity/unit, price, tax, and reference/coding as required. | `Invoice line 2 is missing a valid quantity.` | Stop submission or matching; define allowed unstructured/non-PO line. |
| Quantity | Quantity > 0 for ordinary invoice lines; unit conversion and precision follow PO. Cumulative billed quantity constrained by PO/receipt rules. | `Invoiced quantity exceeds the eligible received quantity.` | Stop matching or route to approved tolerance exception. |
| Price | Unit price agrees with PO or approved contract within configured limit and precision. | `Invoice unit price exceeds the allowed PO tolerance.` | Stop matching / exception queue. |
| GST/VAT | Validate jurisdiction-specific registration and tax treatment; distinguish tax-inclusive/exclusive price. | `GST details do not match the selected tax treatment.` | Stop or tax specialist review; country-specific. |
| Negative values | Negative totals are not ordinary invoices; determine whether credit/debit notes use signed lines or separate document type. | `Negative invoice totals must be submitted as a credit note.` | Stop ordinary invoice; separate note workflow. |
| Credit/debit note | Reference original invoice, supplier/entity/currency, reason, tax treatment, and remaining adjustment capacity. | `Credit note exceeds the available balance on the referenced invoice.` | Stop; route to finance if policy allows override. |
| Attachments | Required original document present, permitted type/size, malware scan complete, content hash recorded. | `A readable invoice document is required.` | Stop if mandatory; quarantine unsafe content. |
| Authorization | Caller may submit for this supplier/entity and requested operation. | `You are not authorized to submit this invoice.` | Stop; return 401/403 according to auth state. |

For every rule, decide whether it runs on draft save, submission, before approval, and again before payment. Persist rule ID/version, input references, outcome, and explanatory result. Avoid treating a temporary downstream outage as a data validation failure: represent it as a retryable integration exception.

## 6. Three-Way Matching Clarifications

### Matching model

Compare the approved PO commitment, eligible received/accepted quantity, and supplier invoice lines. A proposed line comparison is:

1. Confirm supplier, legal entity, currency, PO state, PO line, item/service, and unit of measure.
2. Compute remaining order quantity/value using approved PO amendments and prior invoices/credits.
3. Compute eligible received quantity/value from posted receipts, less returns/reversals and previously invoiced amounts, according to allocation policy.
4. Compare invoice quantity, unit price, line net, tax, freight, and total to PO and receipt evidence.
5. Record quantities, values, variances, tolerance policy version, outcome, and source references.

Two-way matching compares invoice to PO, and is only suitable for categories where receipt evidence is not required (for example, some subscription or utility invoices) after explicit category policy approval. Three-way matching adds receipt/service acceptance evidence. The system must not invent receipt acceptance or settle on incomplete evidence merely because the PO exists.

### Scenario decisions (illustrative, assuming same item/unit and no prior invoice)

| PO / receipt / invoice | Proposed result to discuss |
| --- | --- |
| PO 100, received 100, invoiced 100 | Match quantity. Approve only if unit price, taxes, total, status, supplier, and approval rules also pass. |
| PO 100, received 95, invoiced 100 | 5 units exceed current eligible receipt. Hold/exception unless category allows invoice-before-receipt or configured tolerance. |
| PO 100, received 100, invoiced 105 | 5 units exceed PO quantity as well as eligible receipt; block/exception. PO change order must not be auto-created by invoice processing. |
| PO amount ₹1,00,000, invoice ₹1,05,000 | ₹5,000 variance (5%) requires explicit amount/value tolerance and line analysis; do not infer that 5% is acceptable. |
| PO 100, receipt 60 then 40, invoice 60 then 40 | Cumulative match should pass if each receipt is eligible and prior invoices are allocated exactly once. |
| PO 100, receipt 60, invoice 60, later receipt 40 | First invoice can match 60 if partial billing is allowed; later invoice may match remaining 40. |
| PO 100, receipt 100, invoice 70 + invoice 30 | Both may pass cumulatively; verify no concurrent race overspends PO/receipt balance. |
| PO 100, receipt 100, invoice 100 + invoice 10 | Second invoice exceeds remaining quantity; block or exception, even if each invoice individually references valid PO. |
| PO unit price ₹1,000, invoice unit price ₹1,050 | Compare per-line absolute/percentage tolerance, contract price, tax, and price effective date; route variance per policy. |
| Receipt 95, invoice 100; 5 units damaged/returned | Exclude posted return/reversal only if receipt service provides authoritative event and policy recognizes it. |
| Service PO with no warehouse receipt | Require service-entry approval, milestone acceptance, or approved two-way policy; define evidence. |

### Matching policy questions

- Tolerances: absolute and percentage thresholds, per line versus total, currency precision, aggregation, and whether thresholds differ by category/entity.
- Does price tolerance stack with quantity tolerance? Does a variance below tolerance auto-approve, or only pass matching before normal approval?
- Is invoice tax/freight included in PO comparison? Are taxes matched at line or header level?
- Which PO version applies if PO is amended after submission or approval?
- Are over-receipts, substitute items, unit conversions, and backdated receipts valid?
- How are prior invoices, credit notes, reversals, partial payments, and concurrent invoice submissions allocated?
- Who may override matching, what evidence is mandatory, and is dual approval needed?

Recommended implementation: calculate against a consistent snapshot/version, serialize or lock cumulative balance updates at the relevant business key, and persist the outcome. A matching pass is not equivalent to invoice approval.

## 7. Approval Workflow Clarifications

### Routing questions

- Is the approver determined by legal entity, business unit, department, cost center, PO owner, category, amount, exception type, or a combination?
- Are thresholds based on gross, net, tax-inclusive, functional currency, or PO commitment?
- Can a person approve their own request/PO/invoice? Define separation-of-duties rules.
- Are approvals sequential, parallel, quorum-based, or conditional? Can one approver satisfy multiple steps?
- Who can delegate, for what dates and scope, and how is delegation audited?
- What are working-hours calendars, timeout and escalation periods, and reassignment rules?
- Does any correction invalidate previous approvals? Does a PO amendment trigger reapproval?
- Can approvers approve from email/mobile, and what authentication and audit evidence are required?

### Example workflows (policy proposals only)

| Example | Proposed route | Questions to settle |
| --- | --- | --- |
| PO-backed invoice ₹25,000, within match tolerances | PO owner or cost-center owner, then AP controls if policy requires. | Does threshold permit automatic approval? Is AP review mandatory? |
| Invoice ₹3,50,000, one cost center | Cost-center manager followed by finance approver based on threshold. | Threshold currency/entity, sequential order, and whether PO approval counts. |
| Invoice split across two cost centers | Parallel cost-center approvals, then one finance gate after all complete. | Must each owner approve their allocated amount or full gross amount? |
| Price mismatch over tolerance | AP exception owner resolves evidence; PO owner/Procurement approves override; then normal approval. | Override authority and required change order/contract evidence. |
| Non-PO invoice | Department owner, budget owner, and Finance/AP review. | Mandatory coding, budget check, and spend category exclusions. |

Approval record should include actor, role, decision, timestamp, comments/reason, delegated-by identity, workflow/policy version, invoice revision, and correlation ID. Rejection should require a reason code and explanatory text; any resubmission should preserve prior decisions.

## 8. Exception Handling Clarifications

| Exception | Proposed handling and recovery | Decisions required |
| --- | --- | --- |
| Supplier not found/inactive | Block or hold; AP/master-data queue; recheck after supplier update. | Block vs hold; supplier visibility and SLA. |
| Invalid/closed PO | Hold with PO reference and procurement queue; no silent PO substitution. | Closed PO final-invoice exception and reopen authority. |
| Duplicate invoice | Exact duplicate conflict; suspected duplicate review queue; retain candidate IDs. | Uniqueness scope, matching score, who can release. |
| Receipt missing | Wait/hold and notify receiving/PO owner; retry receipt lookup when event arrives. | Time window, allowed invoice-before-receipt categories. |
| Match/amount/tax mismatch | Persist line-level variance, policy version, owner, due date; route to AP/Procurement/Tax. | Overrides, tolerances, escalation. |
| Approval failure/timeout | Reassign or escalate without changing approval history. | Escalation chain and business calendar. |
| Payment failure/return | Keep liability unpaid, record provider response, prevent blind duplicate instruction; retry only with idempotent payment reference. | Retry caps, bank return workflow, payment reversal. |
| Kafka processing failure | Retry transient errors with backoff; idempotent consumer; DLQ after bounded retries; alert and replay under controlled procedure. | Retry limits, DLQ owner, replay permissions and data repair. |
| Database failure | Roll back local transaction; return retryable error; client uses idempotency key on writes. | Availability SLO, retry budget, failover. |
| ERP/provider unavailable | Circuit breaker, bounded retry, durable pending state/outbox; expose integration delay. | Maximum queue age, manual fallback, reconciliation owner. |
| Invalid event/schema | Quarantine to DLQ with schema/event metadata; alert producer/consumer owners; no infinite retry. | Compatibility policy and remediation SLA. |

Transient technical errors must remain distinct from business rejection. Record exception code, retryability, attempt count, next retry time, owner, and resolution. A manual replay must be authorized, auditable, and safe against duplicate state changes.

## 9. API Clarifications

### API conventions to decide

- Version prefix and naming convention (`/api/v1/invoices` is recommended for a new contract; current code uses `/invoice`).
- JSON decimal representation, date format (`YYYY-MM-DD` for dates, UTC ISO-8601 for timestamps), pagination/sorting, and stable error codes.
- Whether external supplier-facing APIs are separated from internal employee/finance APIs.
- Authentication mechanism, scopes/roles, tenant/entity authorization, idempotency key policy, rate limiting, and audit correlation headers.
- OpenAPI ownership and compatibility policy.

The table below gives an illustrative target contract. It does not claim that unimplemented operations exist.

| API | Method / proposed endpoint | Purpose, request and response shape | Validation and statuses | Auth / idempotency |
| --- | --- | --- | --- | --- |
| Create invoice | `POST /api/v1/invoices` | Request: supplier/entity, supplier invoice number/date, currency, totals, PO reference, lines, document references. Response: invoice ID, status, version, created timestamp. Current API is `POST /invoice` with simpler DTO. | `201`, `400`, `401/403`, `409` duplicate, `422` domain invalid, `5xx` technical. | Supplier submitter or AP; idempotency key required for retry-safe create. |
| Get invoice | `GET /api/v1/invoices` | Filter/page invoices visible to caller; proposed query filters include supplier, status, date range, PO. | `200`, `400` invalid filters, `401/403`. Require pagination and bounded page size. | Role + entity/supplier scope; read is naturally retryable. |
| Get invoice by ID | `GET /api/v1/invoices/{invoiceId}` | Current equivalent: `GET /invoice/{invoiceId}`. Returns invoice response; proposed richer form includes lines, lifecycle, version and links. | `200`, `401/403`, `404`; do not expose another supplier's invoice. | Supplier/employee permissions, tenant/entity check. |
| Update invoice | `PUT` or `PATCH /api/v1/invoices/{invoiceId}` | Update draft or create revision; response includes new version. Define full replace vs partial update. | `200`, `400`, `404`, `409` stale version/state, `422`. | Owner/AP; optimistic `If-Match`/version; idempotent semantics. |
| Submit invoice | `POST /api/v1/invoices/{invoiceId}/submission` | Submit a draft/revision; optional submitter note/document refs; response accepted state and operation ID. | `202` async or `200` synchronous (decision), `400`, `403`, `404`, `409`, `422`. | Submit authority; idempotency key. |
| Validate invoice | `POST /api/v1/invoices/{invoiceId}/validations` | Request validation/revalidation; response validation run ID and current/pending result. | `202`, `200`, `404`, `409`, `422`, `503` dependency unavailable. | AP/service; idempotency by invoice version + rule set. |
| Approve invoice | `POST /api/v1/invoices/{invoiceId}/approvals` | Request: decision `APPROVE`, comment, expected version/task ID. Response decision and resulting state. | `200`, `400`, `403`, `404`, `409` stale/not assigned, `422`. | Assigned approver; no self-approval if prohibited; decision command idempotent. |
| Reject invoice | `POST /api/v1/invoices/{invoiceId}/rejections` | Request: reason code, comment, return-to-supplier/AP flag. Response status/revision guidance. | `200`, `400` missing reason, `403`, `404`, `409`. | Assigned approver; idempotency key. |
| Cancel invoice | `POST /api/v1/invoices/{invoiceId}/cancellation` | Request: reason and expected version. Response resulting state. | `200`, `400`, `403`, `404`, `409` payment already initiated/paid. | AP/authorized supplier before cutoff; idempotent command. |
| Get invoice status | `GET /api/v1/invoices/{invoiceId}/status` | Current lifecycle state, outstanding action, non-sensitive reason codes, timestamps. | `200`, `403`, `404`. | Caller sees only authorized fields. |
| Get invoice history | `GET /api/v1/invoices/{invoiceId}/history` | Paginated immutable lifecycle, validation, matching, approval and payment history. | `200`, `403`, `404`. | AP/auditor or scoped supplier view; sensitive comments filtered. |
| Get invoices by supplier | `GET /api/v1/suppliers/{supplierId}/invoices` | Paginated supplier invoices; status/date filters. | `200`, `400`, `403`, `404` only if supplier identity semantics warrant it. | Supplier can only access own records; internal roles scoped. |
| Get invoices by PO | `GET /api/v1/purchase-orders/{poId}/invoices` | Paginated invoice summary and cumulative amounts by PO. | `200`, `400`, `403`, `404`. | Procurement/AP roles; PO ownership scope. |
| Process payment | `POST /api/v1/invoices/{invoiceId}/payments` or payment-service command | Proposed request: amount, currency, payment-run/reference; response payment instruction ID and state. Prefer Payment Service ownership; invoice service should not directly instruct bank without a defined boundary. | `202`, `400`, `403`, `404`, `409` not payable, `422`, `503`. | Finance/payment role or trusted service; mandatory idempotency and segregation of duties. |

### Example target error body

```json
{
  "timestamp": "2026-11-30T14:30:00Z",
  "status": 409,
  "code": "INVOICE_STATE_CONFLICT",
  "error": "Conflict",
  "message": "The invoice cannot be approved in its current state.",
  "path": "/api/v1/invoices/INV-000042/approvals",
  "correlationId": "c1b6...",
  "fieldErrors": []
}
```

The current error DTO is simpler (`timestamp`, `status`, `error`, `message`, `path`, `validationErrors`). Decide whether to retain it or introduce stable machine-readable codes and correlation identifiers. Never return stack traces, SQL, secrets, or unauthorized supplier details.

## 10. Database Clarifications

### Proposed logical entities and relationships

| Entity/table | Purpose / important columns | Relationships / constraints to decide |
| --- | --- | --- |
| `INVOICE` | Internal ID, tenant/legal entity, supplier/site, supplier invoice number, document type, dates, currency, totals, lifecycle status, source, version, created/updated metadata. | Unique key likely `(entity_id, supplier_id, normalized_invoice_number, document_type)`; confirm scope. FK/reference to lines and history. |
| `INVOICE_LINE` | Invoice line number, description/item, PO line, quantity/unit, unit price, net/tax/gross, coding. | Many lines per invoice; PO line is external reference unless PO data is co-owned. |
| `INVOICE_DOCUMENT` | Original file reference, type, checksum, scan status, source. | Many documents per invoice; binary normally in controlled object store, not database blob by default. |
| `INVOICE_VALIDATION` | Rule, version, outcome, message code, input references, timestamp. | Many runs per invoice revision; immutable result history. |
| `INVOICE_MATCH_RESULT` | PO/receipt line references, quantities/amounts, variance, tolerance/policy version, result. | Many line results per run; preserve evidence snapshots. |
| `INVOICE_APPROVAL` | Workflow/task, assigned actor/group, step, status, due date. | Many tasks per invoice/revision; avoid storing only current approver. |
| `INVOICE_APPROVAL_HISTORY` | Decision, actor/delegate, comments, reason, timestamp, policy version. | Append-only decisions; FK to task and revision. |
| `INVOICE_PAYMENT` | Payment instruction/reference, amount/currency, provider, status, timestamps, idempotency reference. | One-to-many for installments/partial payments; payment authority may be another service. |
| `INVOICE_AUDIT` | Actor, action, entity/version, before/after reference, correlation ID, timestamp. | Append-only, protected from routine mutation; define retention. |
| `INVOICE_EXCEPTION` | Category/code, state, owner, retry metadata, due date, resolution. | One or more exception cases per invoice; do not overwrite historical failures. |
| `INVOICE_OUTBOX` | Event ID, aggregate ID/version, type, payload/schema version, created/published metadata. | Atomic with local state change; publisher retries safely. |

### Persistence decisions

- **Ownership/FKs:** Supplier, PO, receipt, user, and payment data may be in different services/databases. Use stable external identifiers and API/event contracts; avoid cross-service foreign keys.
- **Uniqueness:** Current global unique invoice number may reject legitimate reuse by different suppliers/entities. Decide normalization (trim/case/punctuation), document type, and scope before production migration.
- **Indexes:** Candidate indexes: `(entity_id, supplier_id, normalized_invoice_number)`, `(entity_id, status, created_at)`, `(po_id, status)`, `(supplier_id, invoice_date)`, `(due_date, status)`, plus outbox publication state. Validate with actual access patterns and query plans.
- **Soft delete:** Financial documents should not be physically deleted in ordinary operations. Cancellation/void and retention/legal hold should be explicit, auditable states. Deletion obligations must be resolved with legal/compliance.
- **Audit columns:** `created_at`, `created_by`, `updated_at`, `updated_by`, `version`, source/channel, and correlation ID; timestamps in UTC. Keep business event time distinct from ingestion time.
- **Transactions:** Commit invoice state, transition history, and outbox row atomically in one service database transaction. Do not hold a DB transaction open while calling remote services.
- **Concurrency:** Add optimistic versioning for edits and approval transitions. Protect cumulative PO/receipt balance checks from concurrent submissions using reservation/ledger or a PO-owned atomic validation mechanism.
- **Consistency:** Define authoritative source, read-after-write expectations, and acceptable event propagation delay for supplier/PO/receipt/payment statuses.
- **Schema evolution:** Migrations versioned and backwards-compatible; plan backfill of existing invoice rows and status semantics before adding mandatory fields.

## 11. Microservices Clarifications

### Proposed service ownership

| Service | Owns | Invoice integration |
| --- | --- | --- |
| Invoice Service | Invoice header/lines, invoice revisions, invoice lifecycle, validation/matching results if policy assigns these here, invoice exceptions and outbox. | Orchestrates the invoice process; does not own supplier/PO/receipt master records. |
| Supplier Service | Supplier legal identity, sites, status, tax identifiers and approved remittance profile. | REST snapshot for submission/payment gates and supplier-change events. |
| Purchase Order Service | Requisitions/POs, lines, amendments, commitment and invoicing balance policy. | Query/validate PO and publish PO changes; ideally owns reservation/cumulative PO balance to avoid race conditions. |
| Goods Receipt Service | Receipts, service acceptance, reversals, returns. | Query eligible receipt quantity or consume receipt events; authoritative receipt history remains there. |
| Approval Service | Workflow definitions, tasks, assignment, delegation, decision history. | Receives approval request and emits decision; Invoice Service validates state and records outcome. |
| Payment Service | Payment instruction, payment runs, provider/bank interaction and settlement result. | Receives approved payable command; publishes initiated/completed/failed status with stable payment reference. |
| Notification Service | Delivery attempts, templates, preferences, provider integration. | Consumes lifecycle/assignment events; delivery failure must not roll back invoice transaction. |
| Authentication/Identity | Principals, tokens, roles/groups, identity lifecycle. | JWT/OIDC validation and claims; business authorization additionally checks entity/supplier/task scope. |

### Communication and distributed workflows

- Use synchronous REST when an immediate authoritative answer is needed and the business operation cannot proceed without it (e.g. submission-time supplier/PO check). Define timeout, circuit breaker, fallback, and retry budget.
- Use Kafka for durable lifecycle propagation and long-running work (validation completion, approval decisions, payment status, notifications). Events are at-least-once in practice; consumers must be idempotent.
- Avoid distributed database transactions/2PC across services. Use a saga/process manager for long-running invoice submission → validation → matching → approval → payment. Define compensations (usually hold/cancel/reversal, not deletion).
- Use a transactional outbox in producer services and inbox/deduplication in consumers. Event publication failure must not lose a committed state transition.
- Define ownership of “current invoice status” in Invoice Service and ownership of payment state in Payment Service. Invoice may project payment status but must reconcile with the payment authority.
- Contracts need correlation/causation IDs, schema version, event ID, aggregate ID/version, producer timestamp, and trace context. Do not put bank account numbers, credentials, or unnecessary personal data in events.

## 12. Kafka and Event Clarifications

Topic names below are examples only (`ap.invoice.*.v1`). Decide naming, partition count/key, retention, PII classification, schema registry, retry topics, and DLQ ownership. Suggested partition key is invoice ID for invoice lifecycle ordering; PO-wide balance correctness may require PO-keyed coordination in the PO Service.

| Event | Producer → consumer(s) | Topic / key | Payload essentials | Retry, idempotency, ordering, DLQ |
| --- | --- | --- | --- | --- |
| `InvoiceCreated` | Invoice → search, audit, notification | `ap.invoice.created.v1`, invoice ID | event ID, invoice ID/version, supplier/entity refs, source, time | Outbox; consumer dedupe by event ID; per-invoice order; DLQ after bounded retry. |
| `InvoiceSubmitted` | Invoice → validation/orchestrator | `ap.invoice.submitted.v1`, invoice ID | invoice revision, document refs, actor, correlation ID | Idempotent submission command; process each revision once; retry transient lookups. |
| `InvoiceValidated` | Validation/Invoice → matching/approval | `ap.invoice.validated.v1`, invoice ID | validation run, rule version, outcome, reference IDs | Do not emit success if blocking rules failed; dedupe by run ID; DLQ invalid contract. |
| `InvoiceValidationFailed` | Validation/Invoice → exception, notification | `ap.invoice.validation-failed.v1`, invoice ID | reason codes, retryable flag, rule/version, owner group | Business failures are not blindly retried; corrected revision triggers a new run. |
| `InvoiceMatchCompleted` | Matching/Invoice → Approval | `ap.invoice.match-completed.v1`, invoice ID | match run, PO/receipt refs, variances, policy version | Approval only on eligible outcome; dedupe by match run; ordered after submission/validation. |
| `InvoiceMatchFailed` | Matching/Invoice → exception, procurement | `ap.invoice.match-failed.v1`, invoice ID | line variances, reason code, evidence refs | Retry only if missing/late data may resolve; otherwise exception queue; DLQ technical failure. |
| `InvoiceApprovalRequested` | Invoice → Approval Service | `ap.invoice.approval-requested.v1`, invoice ID | revision, amount/currency/entity/coding, workflow policy version | Approval Service dedupes by task/request ID; maintain per-invoice order. |
| `InvoiceApproved` | Approval → Invoice | `ap.invoice.approved.v1`, invoice ID | task, decision, actor, timestamp, workflow version | Invoice validates current task/revision; dedupe decision ID; DLQ stale/conflicting events. |
| `InvoiceRejected` | Approval → Invoice, supplier portal, notification | `ap.invoice.rejected.v1`, invoice ID | decision/reason, actor, revision, resubmission guidance | Idempotent decision; preserve history; ordered against approval request. |
| `InvoicePaymentInitiated` | Payment → Invoice, audit | `ap.payment.initiated.v1`, payment ID or invoice ID | payment ID, invoice ID, amount/currency, due/run ref | Payment ID idempotency; no duplicate instructions; reconcile late events. |
| `InvoicePaymentCompleted` | Payment → Invoice, ERP/reconciliation | `ap.payment.completed.v1`, payment ID | settlement ref, amount/date, invoice balance | Dedupe settlement ID; order by payment ID; partial payment projection defined. |
| `InvoicePaymentFailed` | Payment → Invoice, exception, notification | `ap.payment.failed.v1`, payment ID | failure category, retryability, provider ref (sanitized) | Bounded retry only when safe; manual review for returned funds; DLQ and alert on consumer failure. |
| `SupplierStatusChanged` | Supplier → Invoice, Payment | `ap.supplier.status-changed.v1`, supplier ID | supplier ID, new status, effective time/version | Consumers re-evaluate eligible invoices; version/dedupe; policy determines in-flight handling. |
| `PurchaseOrderChanged` | PO → Invoice, matching | `ap.purchase-order.changed.v1`, PO ID | PO version/status/line refs, changed fields | Re-evaluate only affected invoices; do not reorder past versions; DLQ stale event. |
| `GoodsReceiptPosted` / `GoodsReceiptReversed` | Receipt → matching | `ap.goods-receipt.*.v1`, PO ID or receipt ID | receipt/version, PO line, qty/unit, reversal reference | Deduplicate receipt ID/version; ordering required for reversal; reconcile missed sequence. |

### Event contract decisions

Are events internal only or part of external integration? Is ordering required globally, per invoice, per PO, or per payment? Which payload fields are classified as confidential? What is the maximum retry schedule and DLQ retention? Who can replay messages and how are replays audited? Define schema compatibility (backward/forward), event versioning, replay behavior, and whether notifications are driven by domain events or a separate notification command.

## 13. Security Clarifications

- **Authentication:** Confirm OIDC/JWT issuer, audience, token lifetime, key rotation, service-to-service identity, and whether supplier portal users are federated.
- **Authorization:** Define roles such as `SUPPLIER_SUBMITTER`, `AP_OPERATOR`, `APPROVER`, `FINANCE`, `PROCUREMENT`, `AUDITOR`, and `ADMIN`; roles alone are insufficient without supplier/entity/business-unit scope.
- **Supplier access:** Enforce ownership from trusted identity-to-supplier mapping; never accept a caller-supplied supplier ID as proof of authorization.
- **Employee/approver access:** Check assignment, delegation validity, entity/cost center, amount authority, and separation of duties for every command.
- **Finance/admin:** Segregate payment release, bank changes, supplier maintenance, and approval override; use dual control for high-risk actions where policy requires it.
- **API security:** TLS, secure headers, schema/size limits, rate limits, input validation, CSRF posture for browser sessions, secrets manager, dependency scanning, and least-privilege DB/service accounts.
- **Data protection:** Classify invoice documents, tax IDs, addresses, bank details, and comments; encrypt in transit/at rest; mask bank/tax data in UI/logs; minimize payloads and event data.
- **Audit/compliance:** Record actor and effective permissions for sensitive reads/writes; protect audit from alteration; define retention, legal hold, export, and access review.
- **Threats:** Prevent IDOR/BOLA on invoice IDs, forged supplier references, duplicate payment replay, event spoofing, unsafe document upload, log injection, and overbroad support access.

Confirm jurisdictions and applicable financial/privacy regulations with Legal and Security. Do not put credentials, full bank account numbers, or invoice binary content in logs or Kafka messages.

## 14. Non-Functional Requirements

Numeric values below are **candidate acceptance targets for discussion**, not approved SLOs. Validate against expected volumes, business calendar, cloud/on-prem constraints, and cost.

| Attribute | Candidate enterprise target | Clarification / technical mapping |
| --- | --- | --- |
| Interactive latency | 95th percentile under 500 ms for simple invoice reads; under 1 s for paginated queries at normal load, excluding downstream dependencies. | Agree payload size, page cap, cache freshness and measurement boundary. |
| Submission throughput | Baseline 20 submissions/s sustained with 3x burst for 15 minutes; async downstream processing. | Obtain annual/month-end peak and batch import volume; load test duplicate/matching contention. |
| Availability | 99.9% monthly for API; higher target for payment-critical components if justified. | Define planned maintenance, dependencies, degraded mode, and error budget. |
| Reliability | No lost committed invoice transitions/events; recover outbox backlog after outage. | Transactional outbox, durable DB, consumer replay and reconciliation. |
| Scalability | Stateless API horizontally scalable; async consumers independently scalable. | Partition strategy and database contention on supplier/PO/invoice keys. |
| Data consistency | Strong consistency within invoice aggregate; eventual consistency for external supplier/PO/payment projections with visible freshness. | Decide maximum staleness (candidate 60 seconds) and whether submission must synchronously verify references. |
| Concurrency | No duplicate invoice creation or overbilling through simultaneous requests. | Unique key + idempotency + DB constraint; atomic reservation or PO Service balance enforcement. |
| Recovery | Candidate RPO ≤ 5 minutes, RTO ≤ 60 minutes for invoice DB; payment reconciliation can require stricter policy. | Business impact analysis and DR architecture must approve these targets. |
| Backup/restore | Encrypted backups, point-in-time recovery, tested restore, document-store backup/retention. | Define restore frequency, geographic separation, key recovery, and audit evidence. |
| Observability | Correlation ID across REST/Kafka; metrics for backlog, failure, age, status counts, payment reconciliation; alert ownership. | Avoid metric labels containing invoice IDs/PII; define dashboards and alert thresholds. |
| Logging | Structured logs; no credentials/bank details; controlled access and retention. | Redaction tests and log retention policy. |
| Maintainability | Versioned APIs/events, automated migrations, contract tests, documented runbooks. | Define compatibility and deprecation window. |
| Accessibility/localization | Accessible workflow screens and localization of dates/currency/messages if required. | Supported languages, timezone, decimal presentation. |
| Compliance | Retain financial evidence per applicable jurisdictions, preserve immutable history, support legal hold. | Legal/Compliance provide exact policies. |

## 15. Edge Cases and Real-Time Scenarios

These are acceptance-test candidates, not fixed policy. Amounts and identifiers are illustrative. “DB” describes intended durable effects; “API” assumes a synchronous command unless marked accepted/async. Exact HTTP and event semantics must be aligned with the API/event contracts.

| # | Scenario: initial state → trigger | Expected behavior | DB changes | API response | Event / exception |
| --- | --- | --- | --- | --- | --- |
| 1 | No invoice → supplier submits valid PO invoice `INV-1042`, PO-7001, ₹25,000 | Create once and begin validation. | Header, lines/docs, audit, idempotency key, outbox. | `201` or `202` per sync decision. | `InvoiceCreated`, then `InvoiceSubmitted`; none if create-only. |
| 2 | Draft → submit without invoice number | Reject submission; preserve draft if drafts allowed. | No submitted revision; record validation attempt if policy says so. | `400/422` with field error. | No submission event; required-field failure. |
| 3 | Existing supplier invoice number in same approved uniqueness scope → create duplicate | Do not create a second liability. | No duplicate invoice; optionally duplicate candidate/audit. | `409` exact duplicate. | No `InvoiceCreated`; duplicate exception. |
| 4 | Similar number/date/amount, but not exact → submit | Route to review without assuming duplicate. | New invoice plus duplicate-candidate exception/link. | `202` pending review or `201` with hold state. | Duplicate-review event; fuzzy match case. |
| 5 | Supplier ID is unknown → submit | Block safely; do not expose another tenant's supplier data. | Persist draft or rejected submission per policy and reason. | `422` or accepted held state. | Validation-failed event; supplier lookup exception if service unavailable. |
| 6 | Supplier becomes blocked after approval but before payment run | Recheck at payment gate and hold instruction. | Hold record; preserve approval; no payment instruction. | Status endpoint shows hold; payment command `409`. | Supplier status event and invoice hold; notify Finance. |
| 7 | PO belongs to another supplier → submit | Reject/hold; never use caller-supplied IDs without ownership check. | No match result as success; exception evidence. | `422/404` policy-dependent. | Validation failure; possible security audit. |
| 8 | PO is closed, no final-invoice exception → submit | Stop and route to Procurement/AP. | Persist failure/exception, no approval task. | `202` held or `422`. | Validation-failed event. |
| 9 | PO-7001 amended after invoice submission | Match against explicitly selected/current PO version; rerun if policy requires. | Store referenced PO version and new validation run. | Status reports revalidation. | `PurchaseOrderChanged`; revalidation command. |
| 10 | Receipt absent at submission for goods invoice | Hold/retry receipt lookup; do not mark matched. | Receipt-pending exception and retry metadata. | `202` accepted/held. | No `InvoiceMatchCompleted`; receipt-wait event. |
| 11 | PO 100, receipt 100, invoice 100 at ₹1,000/unit | Pass quantity match; continue price/tax/approval checks. | Match result with source refs and policy version. | `202` processing or `200` validation result. | `InvoiceMatchCompleted`. |
| 12 | PO 100, receipt 95, invoice 100 | Five units exceed receipt evidence; apply approved tolerance only. | Match failure/exception, variance 5. | `202` held or `422` per API model. | `InvoiceMatchFailed`; owner assigned. |
| 13 | PO 100, receipt 100, invoice 105 | Quantity exceeds PO commitment; no silent PO increase. | Match failure and 5-unit variance. | Held/error response. | `InvoiceMatchFailed`; procurement action. |
| 14 | PO total ₹1,00,000, invoice ₹1,05,000 | Apply approved value tolerance; proposed 5% is not an implicit pass. | Persist 5,000 variance and policy result. | Hold or validation response. | Match failure or pass within approved threshold. |
| 15 | Receipt arrives in two batches, 60 then 40; invoices 60 then 40 | Cumulative allocation matches each quantity once. | Two match allocations tied to receipt batches. | Each progresses if other checks pass. | Receipt events and two match-completed events. |
| 16 | Two invoices concurrently claim last 10 units on PO | Only one consumes remaining entitlement; second is re-evaluated/held. | Atomic balance reservation/ledger; no overspend. | One accepted, other conflict/hold. | One or both match outcomes based on reservation result. |
| 17 | Same PO supports two partial invoices, 70 + 30 | Cumulative billed total reaches 100 and not above. | Separate invoice rows and allocations; PO balance reflects 100. | Both succeed subject to policy. | Separate lifecycle events keyed per invoice. |
| 18 | Invoice unit price ₹1,050 vs PO ₹1,000 | Route based on approved absolute/percent price tolerance and evidence. | Line variance, exception owner, policy version. | Held or matched. | Match failed or completed per policy. |
| 19 | Invoice total does not equal line sum/tax | Block progression and identify calculated difference. | Validation attempt/result; do not overwrite supplier amount. | `422` with total mismatch. | `InvoiceValidationFailed`. |
| 20 | Unsupported currency or PO currency differs | Stop unless approved FX policy supports it. | Currency validation result, no conversion invented. | `422` or held state. | Validation failure; no payment event. |
| 21 | Tax registration/rate invalid | Route to tax/AP resolution; preserve submitted evidence. | Tax validation detail and exception. | `202` held or `422`. | Validation failed; tax queue notification. |
| 22 | Invoice date is in a closed period | Apply period/backdating policy; prevent silent posting. | Validation result and requested exception. | `422` or held. | Period exception event. |
| 23 | Duplicate POST retried after client timeout | Return original result for same idempotency key; do not create twice. | One invoice; key/result stored. | Original `201/202` replayed. | One `InvoiceCreated` event. |
| 24 | Same idempotency key reused with different payload | Reject key misuse. | No new invoice; security/diagnostic record as permitted. | `409` idempotency conflict. | No lifecycle event. |
| 25 | Approver attempts own invoice/PO approval | Enforce separation of duties if configured. | No approval decision; audit denied attempt. | `403`. | No `InvoiceApproved`; security audit. |
| 26 | Two approvers decide simultaneously on same task | First valid decision wins; second is stale and cannot overwrite. | One immutable decision, version increment. | First success; second `409`. | One approval/rejection event. |
| 27 | Approver rejects with no reason | Require reason code/text per policy. | No rejection decision; optional failed command audit. | `400/422`. | No `InvoiceRejected`. |
| 28 | Invoice rejected then supplier corrects amount | Create linked revision; rerun validations/matching and obtain new approvals. | Preserve original revision and rejection; create new version. | Submit returns new revision/status. | New submission event; previous decision remains. |
| 29 | Invoice cancellation requested while pending approval | Cancel only if actor and state permit; revoke tasks. | Cancel transition and approval task closure. | `200` or `409` if disallowed. | `InvoiceCancelled`; notify approver. |
| 30 | Cancellation requested after payment instruction sent | Do not mark simply cancelled; request payment stop/recall and track result. | Payment exception/recall reference; state remains processing/hold. | `202` pending cancellation or `409`. | Payment stop command; later result event. |
| 31 | Partial payment ₹10,000 against ₹25,000 invoice | Track remaining liability and decide partial-paid state. | Payment row, remaining amount/projection. | Payment accepted with payment ID. | `InvoicePaymentInitiated`; status changes on confirmation. |
| 32 | Bank/provider returns payment | Keep unpaid/returned balance accurate; retry only safely. | Failed payment record, sanitized provider code, exception. | Status shows payment failure. | `InvoicePaymentFailed`; no false `PAID`. |
| 33 | Payment completion event delivered twice | Deduplicate by payment/settlement event ID. | One settlement ledger entry; no double balance reduction. | No public command response; state remains correct. | Duplicate acknowledged without duplicate side effect. |
| 34 | Kafka broker unavailable after invoice DB commit | Commit invoice with outbox row; publisher retries later. | Invoice transition and unpublished outbox record. | Command succeeds if durable local commit completed. | Event eventually published; alert on age threshold. |
| 35 | Consumer receives malformed/unknown schema event | Quarantine; do not apply partial state. | Consumer error/DLQ metadata if stored locally. | Not a synchronous API response. | DLQ and alert; no infinite retries. |
| 36 | Supplier/PO service timeout during validation | Treat as retryable dependency outage, not bad invoice data. | Pending validation/integration exception and retry metadata. | `202` or `503` per synchronous contract. | Retry with backoff; circuit-breaker metrics. |
| 37 | Database unavailable during create | No success-shaped response; transaction rolls back. | No invoice/outbox commit. | `503`; client retries with same idempotency key. | No event. |
| 38 | Credit note for ₹5,000 references original invoice | Validate original, currency, tax, unadjusted balance, reason; follow note approvals. | Separate credit-note record linked to original; signed adjustment ledger. | `201/202` according to policy. | Credit-note-created/submitted event (name to approve). |
| 39 | Credit note exceeds remaining invoice balance | Block or route to finance exception. | Failed validation/exception, no applied balance change. | `422` or held. | Validation-failed event. |
| 40 | Receipt reversed after invoice matched but before payment | Recompute match/payability; hold if no longer eligible. | New match run and hold; retain prior result. | Status becomes hold. | `GoodsReceiptReversed`; rematch event. |
| 41 | Payment completed but ERP posting acknowledgement delayed | Show settled vs accounting-posted separately if needed; reconcile without paying again. | Payment success plus ERP-pending integration record. | Status endpoint exposes delayed posting. | ERP retry/outbox; reconciliation alert. |
| 42 | Unauthorized caller guesses invoice ID | Return policy-safe denial/not-found; disclose no invoice content. | Security audit according to policy; no invoice mutation. | `403` or `404` per anti-enumeration policy. | No domain event. |

## 16. Assumptions and Open Questions

### Assumptions for discussion (not approved requirements)

1. Each invoice belongs to one supplier legal entity and one buying legal entity; cross-entity invoices need separate modeling if that is false.
2. Invoice documents and financial records are retained and corrected through revisions/credit notes rather than hard deletion.
3. Supplier, PO, receipt, approval, identity, and payment data have authoritative owners outside the Invoice Service.
4. Invoice submission is durable even if downstream validation is asynchronous.
5. Every lifecycle decision is auditable, and integrations are at-least-once with idempotent handling.
6. A supplier invoice number is not necessarily globally unique; uniqueness likely requires supplier and legal-entity scope, pending decision.
7. Kafka, matching tolerances, workflow, and payment are target capabilities, not currently implemented in this codebase.
8. Amounts are represented with decimal arithmetic; exact currency scale and rounding follow finance policy.
9. A passing match is not itself an approval or a payment authorization.
10. External service failure must be distinguishable from business validation failure.

### Open questions

| ID | Priority | Question / decision | Suggested owner |
| --- | --- | --- | --- |
| OQ-01 | P1 | Which countries, legal entities, currencies, and tax regimes are in the first release? | Product Owner, Finance, Tax |
| OQ-02 | P1 | What is the duplicate key scope and normalization rule? Can suppliers reuse invoice numbers across entities/document types? | AP, Finance, Data |
| OQ-03 | P1 | Is PO mandatory? Which non-PO categories and coding/approval path are allowed? | Procurement, Finance |
| OQ-04 | P1 | Which invoice fields/line items/documents are mandatory at draft, submit, validation, and payment? | AP, Product Owner |
| OQ-05 | P1 | What is the lifecycle state model and exact legal transitions, including rejection, cancellation, hold, and partial payment? | AP, Finance, Product Owner |
| OQ-06 | P1 | Which categories require receipts, and what are the approved quantity/price/amount tolerances? | Procurement, Receiving, Finance |
| OQ-07 | P1 | Who owns supplier, PO, receipt, payment, and identity APIs/events, and are they available/reliable for the release? | Solution Architect, service owners |
| OQ-08 | P1 | What approval matrix, segregation-of-duties rules, override authority, and non-PO route apply? | Finance Controller, Procurement |
| OQ-09 | P1 | Which payment system initiates/settles funds, and how are partial payment, returns, recall, and reconciliation represented? | Treasury, Finance |
| OQ-10 | P1 | What authentication provider, roles, supplier-to-user mapping, entity scope, and API access policy apply? | Security, Identity |
| OQ-11 | P1 | What are target load, peak volumes, latency/availability, RPO/RTO, and business continuity requirements? | Product Owner, SRE |
| OQ-12 | P1 | What retention, privacy, tax, audit, legal hold, and data residency requirements apply? | Legal, Compliance, Security |
| OQ-13 | P2 | Which intake channels (portal, email/OCR, EDI, ERP) and document formats are required? | AP, Product Owner |
| OQ-14 | P2 | What date/term precedence, calendar, closed-period and backdating rules apply? | Finance |
| OQ-15 | P2 | Are GST/VAT calculations performed internally, by an ERP, or by a tax provider? | Tax, Architecture |
| OQ-16 | P2 | How are FX rates sourced and which date/rate is used for matching, accounting and payment? | Treasury, Finance |
| OQ-17 | P2 | Which notifications, templates, languages, channels, and escalation schedules are required? | AP, Product Owner |
| OQ-18 | P2 | What is the PO amendment/revalidation policy for invoices already submitted or approved? | Procurement, AP |
| OQ-19 | P2 | How are credit/debit notes linked, taxed, approved, and applied to open/paid invoices? | Finance, Tax |
| OQ-20 | P2 | What is the API versioning, pagination, error code, idempotency retention, and correlation-ID standard? | Architecture, API platform |
| OQ-21 | P2 | Is `ON_HOLD` a state or an overlay, and which events/roles can place/release a hold? | Product Owner, AP |
| OQ-22 | P2 | What is the event schema registry, topic ownership, retry/DLQ policy, replay approval and retention? | Platform, service owners |
| OQ-23 | P2 | What migration/cutover data and reconciliation evidence are needed from current AP/ERP? | Finance, Data, Delivery |
| OQ-24 | P3 | Are OCR confidence scoring, AI anomaly detection, supplier self-service status, and analytics in a later release? | Product Owner |
| OQ-25 | P3 | Are multi-entity invoices, recurring invoices, subscriptions, and contract milestone billing planned? | Product Owner, Procurement |
| OQ-26 | P3 | Is dynamic workflow configuration required, or are policy changes deployed by release/configuration? | Finance, Architecture |

No P1 should be treated as resolved by the examples in this supplement. Capture decisions, owner, date, rationale, and affected requirements in the decision log below.

## 17. Clarification Decision Log

Initial entries are open placeholders; a blank decision is intentional.

| ID | Clarification | Decision | Owner | Priority | Status |
| --- | --- | --- | --- | --- | --- |
| D-001 | Duplicate key scope and invoice-number normalization | — | AP / Finance | P1 | Open |
| D-002 | PO-required categories and non-PO process | — | Procurement / Finance | P1 | Open |
| D-003 | Mandatory lifecycle states and transition rules | — | Product Owner / AP | P1 | Open |
| D-004 | Three-way matching eligibility and tolerances | — | Procurement / Receiving / Finance | P1 | Open |
| D-005 | Approval matrix and separation of duties | — | Finance Controller | P1 | Open |
| D-006 | Payment authority, partial payments, and bank-return handling | — | Treasury / Finance | P1 | Open |
| D-007 | Countries, currency, tax and accounting-period rules | — | Tax / Finance | P1 | Open |
| D-008 | Authentication, supplier identity mapping, and entity-level access | — | Security / Identity | P1 | Open |
| D-009 | External service ownership and REST/Kafka contracts | — | Solution Architect / Service Owners | P1 | Open |
| D-010 | Availability, throughput, RPO/RTO and retention targets | — | Product Owner / SRE / Compliance | P1 | Open |
| D-011 | Intake channels, file requirements, and OCR/EDI scope | — | AP / Product Owner | P2 | Open |
| D-012 | Kafka topics, schema compatibility, retry and DLQ operations | — | Platform / Service Owners | P2 | Open |

Use only `Open`, `Clarified`, `Approved`, or `Deferred` in the Status column. `Clarified` means the question has an answer; `Approved` means the accountable owner has formally accepted the decision; `Deferred` must include an agreed release/milestone and interim behavior.

## 18. Implementation Recommendations

1. **Spring Boot structure:** Keep API/controller, application service/use cases, domain model/policies, repository adapters, and external integration adapters separate. Use typed request/response contracts, constructor injection, Bean Validation for shape constraints, and domain validation for cross-record rules. Avoid putting workflow logic in controllers.
2. **Microservice boundaries:** Start with Invoice Service owning invoice aggregate and state transitions. Integrate with Supplier, PO, Receipt, Approval, and Payment owners through versioned contracts. Do not split matching into a service solely for technology reasons; decide based on ownership/scale and operational boundaries.
3. **API design:** Version new APIs, use plural resources, pagination, stable error codes, idempotency for create/submit/decision/payment commands, optimistic concurrency, and OpenAPI. Preserve current `/invoice` routes during a compatible transition or document migration/deprecation.
4. **Database:** Model invoice header, lines, revisions, validation/match runs, approval history, payment references, exceptions, audit, and outbox. Add indexes/unique constraints only after approved key scope. Use migrations and version columns; never equate a response-only constant with persisted lifecycle status.
5. **Kafka:** Implement transactional outbox, at-least-once delivery, consumer deduplication, schema evolution, correlation IDs, bounded retry/backoff, DLQ, replay tooling, and backlog/age alerts. Publish events only for committed state.
6. **Validation:** Separate syntactic field checks, business rules, external dependency outcomes, and fraud/duplicate signals. Persist rule/version/results. Make blocking vs warning behavior policy-driven and testable. Recheck volatile supplier, PO, receipt, and payment eligibility at appropriate gates.
7. **Exceptions:** Use a stable error taxonomy, structured API errors, retryable flag, correlation ID, and actionable messages. Persist business exception cases with queue ownership; do not return success on a failed save or disguise provider outage as invalid invoice.
8. **Transactions and sagas:** Use local DB transactions plus outbox. Model validation/approval/payment as durable, resumable workflow steps. Define compensations and reconciliation; do not use distributed locks/transactions as a substitute for ownership.
9. **Security:** Validate JWT/OIDC and enforce object-level authorization on every invoice ID; use trusted supplier mapping and entity scope. Apply separation of duties, least privilege, secret management, PII/financial-data masking, and security audit.
10. **Testing:** Add unit tests for state transitions, duplicate key policy, amount/tax arithmetic, matching tolerances, and authorization policy; repository integration tests against the production database engine where practical; API contract tests; Kafka consumer/outbox idempotency tests; concurrency tests for duplicate/overbilling; workflow and payment failure tests; end-to-end tests for representative scenarios in Section 15.
11. **CI/CD:** Build and test on each change; run static analysis, dependency/CVE scanning, API/event compatibility checks, migration validation, container scanning, and policy/security gates. Promote immutable artifacts through environments; deploy backward-compatible DB and event changes.
12. **Deployment/operations:** Containerize stateless API and consumers separately; use managed DB/Kafka where available; configure secrets externally, TLS, autoscaling, health/readiness probes, graceful consumer shutdown, centralized metrics/traces/logs, dashboards, runbooks, DR restore tests, and payment reconciliation.
13. **Delivery sequence:** First obtain P1 decisions; then implement invoice data/versioning and controlled create/read; add supplier/PO validation and duplicate policy; add receipt/matching and exception queues; integrate approvals; integrate payment and reconciliation; finally expand intake channels, analytics, and automation. Keep each release auditable and operable.

### Suggested acceptance gates before production

- BA/Finance sign-off on invoice required fields, status transitions, duplicate scope, matching tolerances, approval matrix, tax/currency policy, and cancellation/credit-note behavior.
- Architecture sign-off on data ownership, service contracts, event schemas, idempotency, outbox/inbox, security boundaries, and failure recovery.
- QA evidence for the approved acceptance scenarios, including duplicate submission, partial receipts, over-invoicing, approval conflict, payment failure, service outage, and Kafka replay.
- Operations sign-off on SLOs, alert thresholds, exception/DLQ ownership, reconciliation, backup/restore, access reviews, and support runbooks.
- Security/Compliance sign-off on authentication, object-level authorization, data classification, retention, and audit controls.
