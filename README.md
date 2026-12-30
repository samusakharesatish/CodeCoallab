# CodeCollab — Real-Time Collaborative Coding Platform

A full-stack, real-time collaborative coding and technical interview platform where multiple developers can join synchronized rooms, edit code together, sketch on a shared whiteboard, chat live, and execute multi-language code in a sandboxed environment.

---

## ✨ Key Features

- **Real-Time Collaborative Editor:** Synchronized [Monaco Editor](https://microsoft.github.io/monaco-editor/) with live multi-language switching over **WebSockets (STOMP + SockJS)**.
- **Shared Whiteboard & Room Chat:** Interactive HTML5 whiteboard canvas and live room chat with typing indicators.
- **Sandboxed Code Execution:** Multi-language code execution powered by **Judge0 API** (via both REST and WebSocket endpoints), protected by **Redis-backed rate limiting** (5 runs/minute per user/IP) and a 100 KB payload guard.
- **Meet-Style Room & Access Control:** Unique `xxx-xxxx-xxx` room IDs, host join-request approvals, and JWT-authenticated REST + WebSocket channels.
- **Persistent Sessions:** Room state, users, join requests, and chat history stored in **MongoDB**.

---

## 🛠️ Tech Stack

| Layer | Technologies |
| --- | --- |
| **Backend** | Java 21, Spring Boot 3.5, Spring WebSocket (STOMP/SockJS), Spring Security, JWT (`jjwt`), Spring Mail |
| **Frontend** | Next.js 16 (App Router), React 19, TypeScript, Tailwind CSS, Monaco Editor, `@stomp/stompjs`, `sockjs-client` |
| **Database & Cache** | MongoDB, Redis |
| **Code Execution** | Judge0 API |

---

## 🏗️ Architecture Overview

```text
Next.js 16 (React 19 + Monaco Editor + Whiteboard + Chat)
   │
   ├── REST API (JWT Auth, Room Management, Join Requests, /api/code/run)
   └── WebSocket / STOMP (/ws -> /app/* & /topic/*)
          │
          ▼
Spring Boot 3.5 Backend (Java 21)
   ├── AuthChannelInterceptor & JwtAuthenticationFilter
   ├── RoomController, CodeController, DrawController, ChatController, LanguageController
   ├── CodeExecutionController ──► Judge0 API (with Redis rate limiting)
   └── MongoDB (Rooms, Users, Messages, JoinRequests) & Redis
```

---

## 🚀 Getting Started

### Prerequisites
- **Java 21** & **Maven**
- **Node.js 20+** & **npm**
- **MongoDB** & **Redis** instances
- **Judge0 API** endpoint

### 1. Backend Setup (`backend/`)
Configure your environment variables (MongoDB URI, Redis host/port, JWT secret, Judge0 API URL, CORS allowed origins, and mail settings), then run:

```bash
cd backend
./mvnw spring-boot:run
```

### 2. Frontend Setup (`frontend/`)
Install dependencies and start the Next.js development server:

```bash
cd frontend
npm install
npm run dev
```

Open [http://localhost:3000](http://localhost:3000) in your browser.
