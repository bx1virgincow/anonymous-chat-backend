# Anonymous Chat — Backend API Reference

## Base URL
```
http://<host>:8080
```

---

## REST Endpoints

### Register a new anonymous user
```
POST /api/users/register
```
Call once on first app launch. Save the response to local storage.

**Response:**
```json
{
  "userId": "550e8400-e29b-41d4-a716-446655440000",
  "displayName": "Anon4271",
  "shareCode": "A3F9B2",
  "fullShareable": "Anon4271#A3F9B2",
  "isNewUser": true
}
```

---

### Verify an existing user still exists
```
GET /api/users/verify/{userId}
```
Call on every app launch (after the first) to confirm the saved identity is still valid.

**Response:**
```json
{ "userId": "...", "exists": true }
```
If `exists` is `false`, the user was cleaned up — call `/register` again.

---

## WebSocket

**Endpoint:** `ws://<host>:8080/ws`  
**Protocol:** STOMP

### Connect
Open the WebSocket connection, then immediately send a STOMP `SEND` frame to `/app/user.connect`:
```json
{ "userId": "550e8400-e29b-41d4-a716-446655440000" }
```

**Subscribe to these destinations before or right after connecting:**
| Destination | Purpose |
|---|---|
| `/user/queue/connection` | Connection confirmation |
| `/user/queue/messages` | Incoming messages + `MESSAGE_DELETED` events |
| `/user/queue/chats` | `CHAT_REQUEST` / `CHAT_STARTED` events |
| `/user/queue/typing` | Typing indicators |
| `/user/queue/receipts` | Read receipts |

**Connection confirmation response on `/user/queue/connection`:**
```json
{
  "type": "CONNECTED",
  "userId": "...",
  "displayName": "Anon4271",
  "shareCode": "A3F9B2",
  "fullShareable": "Anon4271#A3F9B2"
}
```

---

## STOMP Send Destinations (`/app/...`)

### Start a chat
```
SEND /app/chat.start
```
```json
{
  "targetShareCode": "Anon1234#XYZAB"
}
```
`targetShareCode` accepts either the raw share code (`"XYZAB"`) or the full shareable (`"Anon1234#XYZAB"`).

**Your response on `/user/queue/chats`:**
```json
{
  "type": "CHAT_STARTED",
  "chatId": "...",
  "withUserId": "...",
  "withUserName": "Anon1234",
  "withShareable": "Anon1234#XYZAB",
  "timestamp": "..."
}
```

**Their notification on `/user/queue/chats`:**
```json
{
  "type": "CHAT_REQUEST",
  "chatId": "...",
  "fromUserId": "...",
  "fromUserName": "Anon4271",
  "fromShareable": "Anon4271#A3F9B2",
  "timestamp": "..."
}
```

---

### Send a message
```
SEND /app/chat.send
```
```json
{
  "receiverId": "<their userId>",
  "content": "Hello!",
  "messageId": "<client-generated UUID, optional>"
}
```

**Your echo on `/user/queue/messages`:**
```json
{
  "type": "MESSAGE_SENT",
  "messageId": "...",
  "chatId": "...",
  "timestamp": "...",
  "delivered": true
}
```

**Their incoming message on `/user/queue/messages`:**
```json
{
  "type": "MESSAGE",
  "messageId": "...",
  "chatId": "...",
  "senderId": "...",
  "senderName": "Anon4271",
  "receiverId": "...",
  "content": "Hello!",
  "timestamp": "...",
  "expiresAt": "...",
  "expiresIn": 60
}
```

---

### Mark a message as read
```
SEND /app/chat.read
```
```json
{ "messageId": "<UUID>" }
```
This **deletes the message immediately** from the server. Both parties receive on `/user/queue/messages`:
```json
{
  "type": "MESSAGE_DELETED",
  "messageId": "...",
  "chatId": "..."
}
```
The sender also receives on `/user/queue/receipts`:
```json
{
  "type": "READ_RECEIPT",
  "messageId": "...",
  "chatId": "..."
}
```

---

### Typing indicator
```
SEND /app/chat.typing
```
```json
{ "chatId": "...", "isTyping": true }
```
The other party receives on `/user/queue/typing`:
```json
{ "type": "TYPING", "chatId": "...", "isTyping": true }
```

---

## Message Lifecycle

1. Message is sent → `expiresAt = now + 60s`
2. If receiver **reads** it → deleted immediately, both UIs get `MESSAGE_DELETED`
3. If **not read** within 60 seconds → deleted by the server cleanup job

---

## Error format
All errors arrive on the relevant queue:
```json
{ "type": "ERROR", "message": "User not found", "timestamp": "..." }
```