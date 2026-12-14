# PilotRepo

Understand any public GitHub repository by asking questions in plain English.

## Features

- Add a public GitHub repository and follow indexing with a percentage bar
- Ask questions and get structured answers with source file links
- One-click questions for overview, architecture, files and request flow
- Chat history with rename, delete and clear all
- Delete repositories, switch light or dark mode, and read the built-in guide

## Architecture

```mermaid
flowchart TD
    U([User]) --> F[React + Vite frontend<br/>localhost:5173]
    F -->|REST API| B[Spring Boot backend<br/>localhost:8080]
    B -->|fetch source files| G[GitHub API]
    B -->|embeddings and answers| M[Gemini API]
    B <-->|repositories, code chunks, chats| D[(MySQL<br/>pilotrepo)]

    classDef app fill:#7565e8,color:#fff,stroke:#4b3fc4
    classDef ext fill:#ebe9fd,color:#1b2033,stroke:#7565e8
    class F,B app
    class G,M,D ext
```

## How it works

**Indexing a repository**

1. The backend downloads the supported source files from GitHub.
2. Each file is split into overlapping chunks.
3. Each chunk is converted into an embedding (a list of numbers describing its meaning).
4. Chunks and embeddings are saved in MySQL, so indexing can resume.

**Answering a question**

1. The question is converted into an embedding.
2. The backend finds the most similar code chunks.
3. Those chunks are sent with the question to generate the answer.
4. The answer appears with links to the source files.

## Technologies

| Part | Used |
|---|---|
| Frontend | React, Vite, CSS |
| Backend | Java 21, Spring Boot, Spring Data JPA, Maven |
| Database | MySQL 8 |
| Services | GitHub API, Gemini API |

## Project structure

```text
PilotRepo/
  backend/
    src/main/java/com/pilotrepo/backend/
      controller/   REST endpoints
      service/      GitHub, chunking, search and answers
      model/        database entities
      repository/   database access
    src/main/resources/application.properties
  frontend/
    src/            App.jsx, App.css, main.jsx
```

## Setup

You need Java 21, Node.js, MySQL 8 and a Gemini API key.

1. Create the database: `CREATE DATABASE pilotrepo;`
2. Set your MySQL login in `application.properties`.
3. Start the backend:

```powershell
cd backend
$env:GEMINI_API_KEY="your-key"
.\mvnw.cmd spring-boot:run
```

4. Start the frontend in a second window:

```powershell
cd frontend
npm install
npm run dev
```

5. Open http://localhost:5173

## Limitations

- Only public repositories are supported.
- Large repositories index slowly on the free Gemini quota.
- Answers can be wrong, so check important details in the linked files.

## Copyright

(c) 2026 Suvetha. All rights reserved.