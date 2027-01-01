# Orbbit - Product Vision and Roadmap

## Vision

Orbbit is a real-time web app with themed spaces for studying or casually talking. Each user appears as an avatar (eventually their profile photo) and moves around a simple 2D floor plan.

## Product flow

**Feed > Room (a theme) > Map with tables (topics) > Sit down > Table view**

## Room

- Clicking the floor moves the avatar; clicking a table moves the avatar there and seats them.
- Keep movement intentionally simple: no collisions, sprites, or pathfinding.
- Doors at the top and bottom lead to similar topics. Left and right doors lead to different topics the user might enjoy.
- Optional statuses: studying, free to chat, and do not disturb.
- Do not add a Pomodoro timer.

## Table view

- Main area on the left: images, screen sharing, and notes, with the layout inspired by a video page.
- Right side: live chat for the table.
- Fixed images can have clickable topic callouts positioned with percentage-based x/y coordinates.
- Later: optional per-table calls, with microphone and camera off by default.

## Social

- Clicking another user's avatar opens their profile.
- Friend requests support sending, accepting, declining, and removing friends.
- Private user-to-user chat has saved history and a familiar messenger-style experience.
- Public profiles use `/{username}` routes.
- Usernames are unique and cannot use reserved routes or words such as `login`, `feed`, `rooms`, and `settings`.

## Technical direction

- Frontend: React, TypeScript, Vite, `@stomp/stompjs`, and a `div`/CSS-based map.
- Backend: Java, Spring Boot, Maven, and STOMP over WebSocket.
- Repository layout: `/backend` and `/frontend`.
- Later product capabilities may use Spring Security and LiveKit.
- Keep application code and commits in English. Use Conventional Commits for commit messages.
- The server is authoritative for room state. Clients request actions; they do not decide shared state.
- Keep coordinates as percentages so movement and callouts scale with the map.

## Milestones

1. **Real-time avatar movement:** two browser tabs see each other's avatar move; clients publish to `/app/rooms/{roomId}/move`; all room clients subscribe to `/topic/rooms/{roomId}`; coordinates are percentages; disconnecting removes the avatar.
2. **Rooms, tables, and table chat:** a curated room/table catalog, sitting at a table, and live table chat.
3. **Accounts, login, and profiles.**
4. **Friend relationships and private chat.**
5. **Images, topic callouts, calls, and screen sharing.**

Deliver one milestone at a time. Do not start a later milestone merely because it appears in this roadmap; wait for the user to request it.

## Current project baseline

- The React/Vite frontend and Spring Boot backend exist.
- Milestone 1 is implemented: avatars move in real time over STOMP, and disconnecting removes their presence.
- PostgreSQL via Docker Compose, Spring Data JPA, and Flyway migrations were added ahead of the original milestone sequence. The database stores active avatar presence, which is cleared on backend startup to prevent stale avatars after a crash. Accounts and public profiles are persisted; movement history is not.
- Milestone 2 is implemented as an initial curated catalog: the feed lists themed rooms, each room has topic tables, clicking a table seats the avatar and opens its live chat, and only seated avatars can send table messages. Room and table paths use their catalog slugs; saved chat history is loaded with the latest 100 messages and new messages are broadcast over STOMP.
- Milestone 3 is implemented: visitors can continue as guests, while registered users can sign up and log in with a username and password, maintain a public profile at `/{username}`, and use their server-verified profile identity as their room avatar. Passwords are BCrypt-hashed; authentication uses a session cookie and CSRF protection. Usernames are currently immutable, and there is no email, friendship, or private chat.
- The initial catalog is seeded through Flyway. Visitor-created rooms and tables are not implemented.
- Avatar movement is a smooth CSS glide; it is not sprite-based walking or pathfinding.

The current code and tests define implemented behavior. This roadmap defines product intent and planned work; update the baseline as milestones ship, without silently changing the vision or expanding the currently requested milestone.
