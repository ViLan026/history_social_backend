## Project Overview

History Social is a social networking platform designed for people who are interested in history and historical research. Users can share historical knowledge through posts, provide reference materials, interact with other users' content, and follow people with similar interests.

The project aims to:

- Create a community for sharing historical knowledge.
- Allow users to create and manage content.
- Provide social interaction features between users.
- Manage users and content through an administration system.
- Build a modular and maintainable backend architecture that can be extended over time.

## Tech Stack

- **Backend:** Spring Boot
- **Frontend:** Next.js (App Router)
- **Database:** PostgreSQL
- **Media Storage:** Cloudinary

## Backend Architecture

The project follows the **Modular Monolith** architecture. The entire backend runs as a single Spring Boot application, while its codebase is organized into separate modules based on business domains.

Each module has its own responsibilities, keeping the codebase organized and making it easier to develop, maintain, and extend.

```text
src/main/java/com/example/history_social_backend
├── common
│   ├── constant
│   ├── domain
│   ├── response
│   └── utils
├── core
│   ├── configuration
│   ├── exception
│   └── security
└── modules
    ├── ai
    ├── auth
    ├── bookmark
    ├── comment
    ├── dashboard
    ├── follow
    ├── media
    ├── notification
    ├── onthisday
    ├── post
    ├── reaction
    ├── report
    └── user
```

### Core

The `core` package contains shared application infrastructure and cross-cutting concerns:

- **SecurityConfig:** Configures Spring Security.
- **CustomJwtDecoder:** Handles JWT decoding.
- **JwtAuthenticationEntryPoint:** Handles unauthenticated access attempts.
- **GlobalExceptionHandler:** Provides centralized exception handling.
- **AppException and ErrorCode:** Manage application-specific errors.
- **SecurityUtils:** Provides utility methods for accessing authenticated user information.

### Module Structure

Each business module follows a consistent structure:

- **Controller:** Handles HTTP requests and returns HTTP responses.
- **Service:** Contains business logic.
- **Repository:** Handles data access and database operations through JPA.
- **Domain:** Defines domain objects and database entities.
- **DTO:** Defines API request and response data structures.
- **Mapper:** Converts between entities and DTOs.

## Related Repositories

- **Frontend:** https://github.com/ViLan026/history-social-frontend