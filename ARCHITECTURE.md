\# KRiKBUZZ LIVE – Architecture



\## 1. System Overview



KRiKBUZZ LIVE is an AI-powered real-time cricket match platform.



\### Technology Stack



\- Frontend: React.js

\- Backend: Java Spring Boot

\- Database: PostgreSQL

\- Real-time communication: WebSocket

\- AI integration: Gemini API

\- Containerization: Docker

\- Deployment: Render



\## 2. Architecture Diagram



```text

&#x20;            Fans / Users

&#x20;                 |

&#x20;                 v

&#x20;          React Frontend

&#x20;                 |

&#x20;            REST API

&#x20;                 |

&#x20;                 v

&#x20;         Spring Boot Backend

&#x20;          /       |        \\

&#x20;         /        |         \\

&#x20;        v         v          v

&#x20;   PostgreSQL  WebSocket   Gemini AI

&#x20;                   |

&#x20;                   v

&#x20;             Connected Fans



Optional multi-instance architecture:



&#x20;      Backend Instance 1

&#x20;               |

&#x20;             Redis

&#x20;               |

&#x20;      Backend Instance 2

```



Note: The deployed Render version currently uses a single backend instance. Redis-based multi-instance communication is supported in the project configuration but is not claimed as a deployed feature.



\## 3. Main Modules



1\. Authentication and authorization

2\. Live cricket match simulator

3\. Ball-by-ball score updates

4\. WebSocket real-time communication

5\. Match predictions and leaderboard

6\. Fan chat and moderation

7\. AI commentary

8\. Ask the Match

9\. Innings summaries



\## 4. Data Model



The application uses PostgreSQL for persistent storage.



Main data entities include:



\- Users: user identity, email, password hash and role.

\- Balls: match ID, innings, sequence number, batter, bowler, runs and delivery information.

\- Predictions: user predictions for an upcoming over.

\- Chat: user messages associated with a match.

\- Summaries: AI-generated innings summaries.



\## 5. Real-Time Data Flow



1\. The simulator generates a cricket delivery.

2\. The backend stores the delivery in PostgreSQL.

3\. The backend publishes the delivery to connected WebSocket clients.

4\. The frontend receives the event and updates the scoreboard.

5\. Reconnecting clients can retrieve missed deliveries using sequence numbers.



\## 6. AI Integration



Gemini is used for:



\- Ball-by-ball commentary.

\- Ask the Match responses.

\- Chat moderation.

\- Innings summaries.



AI responses are checked against available match data to reduce unsupported information.



\## 7. Technical Trade-offs



\- Five-over innings are used to make demonstrations faster.

\- PostgreSQL provides persistent match and user data.

\- WebSockets provide real-time score delivery.

\- AI processing is asynchronous where appropriate to avoid blocking ball delivery.

\- Redis pub/sub supports communication between backend instances in the project configuration.



\## 8. Current Deployment Limitations



\- Render currently runs one backend instance.

\- Redis-based multi-instance deployment has not been verified on Render.

\- The application uses a five-over demonstration format.



\## Multi-Instance Scalability



KRiKBUZZ LIVE is designed to support horizontal scaling using multiple Spring Boot instances, Redis Pub/Sub for real-time event sharing, and PostgreSQL as shared persistent storage.



The current Render deployment uses one backend instance because the Free plan supports only one instance per service. Multi-instance production deployment requires an eligible paid plan and Redis configuration.



\*\*Future scaling:\*\* Deploy multiple backend instances, enable Redis Pub/Sub, and use distributed locking to prevent duplicate match simulation.

