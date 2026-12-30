# NAJDA — Documentation

This folder holds the project's software engineering documentation.

```
docs/
├── NAJDA Software Engineering Documentation.pdf   ← the documentation
└── diagrams/        UML and architecture diagrams as PNG images
```

## The documentation

[`NAJDA Software Engineering Documentation.pdf`](NAJDA%20Software%20Engineering%20Documentation.pdf) is the single, complete
specification of the platform. It is organised as follows.

| Chapter | Content |
|---|---|
| 1 Introduction | Purpose, project overview, objectives, scope, methodology, conventions |
| 2 Stakeholders and System Actors | The ten roles, how accounts are created, external systems, role capability matrix |
| 3 Functional Requirements | Requirements by capability, with priority and platform |
| 4 Non-Functional Requirements | Security, privacy, performance, reliability, usability, maintainability |
| 5 User Stories | Stories per capability area |
| 6 Use Case Analysis | Use-case diagrams and full specifications (UC-1 to UC-69) |
| 7 System Architecture and Design | Architecture, AI components, clients, deployment, data model and dictionary, class, state, activity and sequence diagrams, security design |
| 8 Business Rules | Rules that keep the service safe and fair |
| 9 Testing Strategy | Approach, the automated tests in the repository, verification scenarios |
| 10 Requirements Traceability Matrix | Requirements ↔ use cases ↔ modules ↔ tests |
| 11–12 | Assumptions, constraints, design decisions, future work |
| Appendices | Technology stack, API reference, configuration reference, glossary |

## Diagrams

Every diagram in the PDF is available as a standalone PNG in [`diagrams/`](diagrams/README.md). Their sources are kept
outside the repository.

## Keeping the documentation current

1. Edit the relevant diagram source and render it again to refresh the PNGs.
2. Update the matching section of the document and re-export the PDF.
3. When a requirement, use case, business rule or endpoint changes, update the traceability matrix (chapter 10) and the
   API appendix so the document keeps matching the code.
