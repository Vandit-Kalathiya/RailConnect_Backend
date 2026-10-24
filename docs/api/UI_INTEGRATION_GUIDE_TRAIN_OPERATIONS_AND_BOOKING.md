# RailConnect — UI Integration Guide: Train Operations, Simulation & Booking

> **Document Version:** `3.0.0-PROD`  
> **Target Audience:** Frontend Web & Mobile Teams (React, Next.js, Vue, React Native), UX Designers, Full-Stack Engineers  
> **Gateway Base URL:** `http://localhost:4000` (Production: `https://api.railconnect.io`)  
> **Notification WebSocket:** `ws://localhost:4000/ws-notify` (Edge routed via API Gateway)  
> **Simulation WebSocket:** `ws://localhost:4000/ws/simulation` (Edge routed via API Gateway)  

---

## Table of Contents
1. [Architecture & Edge Gateway Flow](#1-architecture--edge-gateway-flow)
2. [TypeScript Interfaces & Models](#2-typescript-interfaces--models)
3. [Admin UI: Train Provisioning & Rake Builder](#3-admin-ui-train-provisioning--rake-builder)
4. [Dispatcher UI: Operations Control & Simulation Radar](#4-dispatcher-ui-operations-control--simulation-radar)
5. [Passenger UI: Enhanced Train Search Engine](#5-passenger-ui-enhanced-train-search-engine)
6. [Passenger UI: Booking, Payment & PNR Tracking](#6-passenger-ui-booking-payment--pnr-tracking)
7. [Real-Time WebSocket & Alerts Integration](#7-real-time-websocket--alerts-integration)
8. [Common Gotchas & Best Practices](#8-common-gotchas--best-practices)

---

## 1. Architecture & Edge Gateway Flow

All client requests must target the **API Gateway** on port `4000`. The gateway handles JWT authentication, CORS, rate limiting, and injects downstream security context headers (`X-User-Id`, `X-User-Roles`).

```mermaid
sequenceDiagram
    autonumber
    actor Admin as Admin / Dispatcher UI
    actor User as Passenger UI
    participant GW as API Gateway (:4000)
    participant Catalog as Train Catalog (:4002)
    participant Sim as Simulation Engine (:4008)
    participant Booking as Booking Service (:4003)
    participant Notify as Notification Service (:4005)

    %% Admin Flow
    Admin->>GW: POST /api/v1/trains/full (Rake template + return pair)
    GW->>Catalog: Injects X-User-Roles: ROLE_ADMIN
    Catalog-->>Admin: Train & Return Pair Created (Inventory Primed)

    Admin->>GW: POST /api/v1/simulations/{id}/trains/schedule
    GW->>Sim: Schedule Catalog Train onto Track Network
    Sim-->>Admin: Train Placed with Live GPS & Platform

    %% User Search Flow
    User->>GW: GET /api/v1/trains?origin=Mumbai&destination=Ahmedabad&travelDate=2026-10-23
    GW->>Catalog: Public Read (Fuzzy City & Station Code Resolved)
    Catalog-->>User: List of Bookable Trains & Class Availabilities

    %% User Booking Flow
    User->>GW: POST /api/v1/bookings (Create Reservation)
    GW->>Booking: Injects X-User-Id
    Booking-->>User: PNR Generated (Status: PENDING)

    User->>GW: POST /api/v1/bookings/{pnr}/confirm
    GW->>Booking: Confirm Seat & Fare
    Booking->>Notify: Kafka booking.events (BookingConfirmed)
    Notify-->>User: STOMP Push & Email Confirmation

    %% Background Departure Alert
    Note over Booking,Notify: 5-Min Cron Scans Upcoming Departures
    Booking->>Notify: Kafka booking.events (DepartureReminder)
    Notify-->>User: STOMP Alert & Departure Reminder Email
```

---

## 2. TypeScript Interfaces & Models

Create a shared file in your frontend project (e.g., `src/types/railconnect.ts`):

```typescript
// ==========================================
// Generic API Response Envelope
// ==========================================
export interface ApiResponse<T> {
  success: boolean;
  message: string;
  data: T;
  error?: {
    code: string;
    message: string;
  };
  timestamp: string;
  correlationId?: string;
}

// ==========================================
// Rake Templates & Coach Types
// ==========================================
export type TrainType =
  | 'VANDE_BHARAT'
  | 'RAJDHANI'
  | 'SHATABDI'
  | 'TEJAS'
  | 'SUPERFAST'
  | 'EXPRESS'
  | 'GARIB_RATH'
  | 'AMRIT_BHARAT'
  | 'SPECIAL';

export type TravelClass =
  | '1A'  // First AC
  | '2A'  // 2-Tier AC
  | '3A'  // 3-Tier AC
  | '3E'  // 3-Tier AC Economy
  | 'EC'  // Executive Chair Car
  | 'CC'  // AC Chair Car
  | 'SL'  // Sleeper Class
  | '2S'  // Second Sitting
  | 'UR'; // Unreserved / General

export interface CoachTemplateItem {
  coachNumber: string; // e.g. "C1", "E1", "B2"
  travelClass: TravelClass;
  totalSeats: number;
}

export interface RakeTemplateDto {
  code: string; // e.g. "VANDE_BHARAT_16"
  name: string;
  description: string;
  trainType: TrainType;
  totalCoaches: number;
  totalCapacity: number;
  classBreakdown: Record<string, number>;
  coaches: CoachTemplateItem[];
}

// ==========================================
// Train Creation Models
// ==========================================
export interface ScheduleStopInput {
  stationCode: string;
  stopNumber: number;
  arrivalTime?: string | null;   // "HH:mm" (null for source stop)
  departureTime?: string | null; // "HH:mm" (null for destination stop)
  haltDurationMinutes?: number;
  distanceFromSourceKm: number;
  dayNumber?: number;            // default 1
  platformNumber?: string;       // default "1"
}

export interface CreateFullTrainRequest {
  trainNumber: string;
  trainName: string;
  trainType: TrainType;
  sourceStationCode: string;
  destinationStationCode: string;
  runsOnDays?: string;           // "MON,TUE,WED,THU,FRI,SAT,SUN"
  rakeTemplateCode?: string;     // e.g. "VANDE_BHARAT_16"
  inventoryDaysAhead?: number;   // default 60 (up to 120)
  createReturnTrain?: boolean;   // Automatically builds reverse train
  returnTrainNumber?: string;
  returnTrainName?: string;
  schedules: ScheduleStopInput[];
}

export interface FullTrainResponse {
  trainId: string;
  trainNumber: string;
  trainName: string;
  trainType: string;
  sourceStationCode: string;
  destinationStationCode: string;
  runsOnDays: string;
  totalCoaches: number;
  totalCapacity: number;
  totalStops: number;
  inventoryDaysGenerated: number;
  returnTrainId?: string;
  returnTrainNumber?: string;
}

// ==========================================
// Simulation Scheduling Models
// ==========================================
export interface ScheduleSimulationTrainRequest {
  trainNumber: string;
  journeyDate?: string;          // YYYY-MM-DD
  priority?: number;             // 1 (Highest) - 5 (Freight/Slow)
  autoStartIfPast?: boolean;     // default true
  departureTimeOverride?: string;// "HH:mm"
}

export interface LiveTrainRuntimeState {
  trainOperationId: string;
  trainNumber: string;
  trainName: string;
  state: 'SCHEDULED' | 'BOARDING' | 'RUNNING' | 'HALTED' | 'TERMINATED' | 'CANCELLED';
  currentSpeedKmh: number;
  percentThroughSection: number;
  latitude: number;
  longitude: number;
  currentStationCode: string;
  nextStationCode: string;
  destinationStationCode: string;
  currentPlatformNumber: string;
  currentPriority: number;
  delayMinutes: number;
  actualDepartureTime?: string;
}

// ==========================================
// Search & Booking Models
// ==========================================
export interface AvailabilityResponse {
  trainNumber: string;
  travelDate: string;
  travelClass: TravelClass;
  status: 'AVAILABLE' | 'RAC' | 'WAITLIST' | 'REGRET';
  availableSeats: number;
  racAvailable: number;
  waitlistAvailable: number;
  fare: number;
}

export interface TrainSearchResponse {
  trainId: string;
  trainNumber: string;
  trainName: string;
  trainType: TrainType;
  originStationCode: string;
  destinationStationCode: string;
  departureTime: string;
  arrivalTime: string;
  durationMinutes: number;
  travelDate: string;
  classAvailabilities: AvailabilityResponse[];
  departed: boolean;
  bookable: boolean;
  departureStatus: 'ON_TIME' | 'SCHEDULED' | 'DEPARTED';
  minutesUntilDeparture?: number;
}

export interface PassengerInput {
  name: string;
  age: number;
  gender: 'M' | 'F' | 'O';
  berthPreference?: 'LOWER' | 'MIDDLE' | 'UPPER' | 'SIDE_LOWER' | 'SIDE_UPPER' | 'WINDOW' | 'AISLE';
}

export interface CreateBookingRequest {
  trainNumber: string;
  travelDate: string; // YYYY-MM-DD
  travelClass: TravelClass;
  originStationCode: string;
  destinationStationCode: string;
  departureTime?: string;
  passengers: PassengerInput[];
}

export interface BookingDto {
  id: string;
  pnr: string;
  userId: string;
  trainId: string;
  trainNumber: string;
  trainName: string;
  travelDate: string;
  travelClass: TravelClass;
  originStationCode: string;
  destinationStationCode: string;
  departureTime: string;
  status: 'PENDING' | 'CONFIRMED' | 'CANCELLED' | 'WAITLIST';
  totalFare: number;
  departureAlertSent: boolean;
  passengers: Array<{
    id: string;
    name: string;
    age: number;
    gender: string;
    allocatedSeat?: string; // e.g. "C1-14"
    status: string;
  }>;
}
```

---

## 3. Admin UI: Train Provisioning & Rake Builder

### 1. Fetch Standard Rake Templates
Populate a dropdown in the Admin Train Creation wizard:
```typescript
async function getRakeTemplates(token: string): Promise<RakeTemplateDto[]> {
  const res = await fetch('http://localhost:4000/api/v1/trains/rake-templates', {
    headers: { Authorization: `Bearer ${token}` }
  });
  const json: ApiResponse<RakeTemplateDto[]> = await res.json();
  return json.data;
}
```

### 2. Submit Complete Train Creation
```typescript
async function createFullTrain(
  payload: CreateFullTrainRequest,
  token: string
): Promise<FullTrainResponse> {
  const res = await fetch('http://localhost:4000/api/v1/trains/full', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${token}`
    },
    body: JSON.stringify(payload)
  });

  const json: ApiResponse<FullTrainResponse> = await res.json();
  if (!json.success) {
    throw new Error(json.error?.message || 'Failed to create train');
  }
  return json.data;
}
```

#### UI UX Recommendation:
- Provide a toggle: `Auto-create Return Train Pair`.
- When toggled ON, automatically prompt for `Return Train Number` (e.g. `20902`) and pre-fill reversed schedules.

---

## 4. Dispatcher UI: Operations Control & Simulation Radar

### 1. Schedule a Train into Simulation
```typescript
async function scheduleTrainInSimulation(
  simulationId: string,
  payload: ScheduleSimulationTrainRequest,
  token: string
) {
  const res = await fetch(
    `http://localhost:4000/api/v1/simulations/${simulationId}/trains/schedule`,
    {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`
      },
      body: JSON.stringify(payload)
    }
  );
  return await res.json();
}
```

### 2. Live GPS Radar Polling or Initial State
```typescript
async function getLiveTrains(simulationId: string): Promise<LiveTrainRuntimeState[]> {
  const res = await fetch(
    `http://localhost:4000/api/v1/simulations/${simulationId}/trains/live`
  );
  const json = await res.json();
  return json; // Array of LiveTrainRuntimeState
}
```

### 3. Deploy Ad-Hoc Special Train (Emergency / Relief / Special)
```typescript
async function deployAdhocTrain(simulationId: string, token: string) {
  const res = await fetch(
    `http://localhost:4000/api/v1/simulations/${simulationId}/trains/deploy-adhoc`,
    {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`
      },
      body: JSON.stringify({
        trainNumber: '09001',
        trainName: 'Festival Special Superfast',
        trainType: 'SPECIAL',
        sourceStationCode: 'MMCT',
        destinationStationCode: 'NDLS',
        priority: 2,
        intermediateStops: ['ST', 'BRC', 'RTM', 'KOTA']
      })
    }
  );
  return await res.json();
}
```

---

## 5. Passenger UI: Enhanced Train Search Engine

### Query Contract
- `origin`: Station Code (`MMCT`), Station Name (`Mumbai Central`), or City (`Mumbai`).
- `destination`: Station Code (`GNC`), Station Name (`Gandhinagar`), or City (`Ahmedabad`).
- `travelDate`: `YYYY-MM-DD`.

```typescript
async function searchTrains(
  origin: string,
  destination: string,
  travelDate: string
): Promise<TrainSearchResponse[]> {
  const params = new URLSearchParams({
    origin: origin.trim(),
    destination: destination.trim(),
    travelDate
  });

  const res = await fetch(`http://localhost:4000/api/v1/trains?${params.toString()}`);
  const json: ApiResponse<TrainSearchResponse[]> = await res.json();
  
  if (!json.success) {
    throw new Error(json.message || 'Train search failed');
  }
  return json.data;
}
```

#### UI Card Render Guidelines:
- Display `trainNumber` and `trainName` with a badge for `trainType` (e.g. vibrant Orange for `VANDE_BHARAT`, Red for `RAJDHANI`).
- Show `departureTime` $\rightarrow$ `arrivalTime` with computed `durationMinutes`.
- Render class tiles for each item in `classAvailabilities`:
  - If `status === 'AVAILABLE'`, show Green badge with `availableSeats` seats & fare.
  - If `status === 'RAC'`, show Yellow badge with `racAvailable`.
  - If `status === 'WAITLIST'`, show Orange badge with `waitlistAvailable`.
  - Disable card booking button if `departed === true`.

---

## 6. Passenger UI: Booking, Payment & PNR Tracking

### Step 1: Initiate Booking (Seat Hold)
```typescript
async function createBooking(
  request: CreateBookingRequest,
  token: string
): Promise<BookingDto> {
  const res = await fetch('http://localhost:4000/api/v1/bookings', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${token}`
    },
    body: JSON.stringify(request)
  });
  const json: ApiResponse<BookingDto> = await res.json();
  return json.data;
}
```

### Step 2: Confirm Booking (Post-Checkout)
```typescript
async function confirmBooking(
  pnr: string,
  allocatedSeats: string[],
  token: string
): Promise<BookingDto> {
  const res = await fetch(`http://localhost:4000/api/v1/bookings/${pnr}/confirm`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${token}`
    },
    body: JSON.stringify({
      status: 'CONFIRMED',
      allocatedSeats
    })
  });
  const json: ApiResponse<BookingDto> = await res.json();
  return json.data;
}
```

### Step 3: PNR Status Lookup
```typescript
async function lookupPnr(pnr: string) {
  const res = await fetch(`http://localhost:4000/api/v1/bookings/pnr/${pnr}`);
  const json = await res.json();
  return json.data;
}
```

---

## 7. Real-Time WebSocket & Alerts Integration

### A. Notification & Departure Alert Channel (`ws://localhost:4000/ws-notify`)

Uses **STOMP over SockJS/WebSocket**.

#### 1. Setup Client (using `@stomp/stompjs`):
```typescript
import { Client } from '@stomp/stompjs';

export function connectNotificationSocket(userId: string, onAlert: (msg: any) => void) {
  const client = new Client({
    brokerURL: 'ws://localhost:4000/ws-notify',
    reconnectDelay: 5000,
    heartbeatIncoming: 4000,
    heartbeatOutgoing: 4000,
  });

  client.onConnect = () => {
    console.log('Connected to RailConnect Notification Broker');

    // Subscribe to private user channel
    client.subscribe(`/topic/user/${userId}/booking`, (message) => {
      const payload = JSON.parse(message.body);
      console.log('Real-Time Booking / Alert Received:', payload);
      onAlert(payload);
    });
  };

  client.activate();
  return client;
}
```

#### 2. Event Types Delivered to UI:
| `eventType` | Trigger | UI Action |
| :--- | :--- | :--- |
| `BookingConfirmed` | Payment success / Booking confirmed | Show confetti popup, update PNR status to `CONFIRMED`. |
| `DepartureReminder` | Automated 5-min alert job | Show push alert: `"Your train departs in X hours!"` |
| `BookingCancelled` | Ticket cancelled | Update status to `CANCELLED`, show refund amount. |

---

### B. Simulation Live Radar Channel (`ws://localhost:4000/ws/simulation`)

Subscribes to live train movement, platform changes, and dispatch decisions.

```typescript
export function connectSimulationRadar(
  simulationId: string,
  onTrainUpdate: (train: LiveTrainRuntimeState) => void
) {
  const client = new Client({
    brokerURL: 'ws://localhost:4000/ws/simulation',
    reconnectDelay: 3000,
  });

  client.onConnect = () => {
    // Live train positions stream
    client.subscribe(`/topic/simulation/${simulationId}/trains`, (message) => {
      const trainState: LiveTrainRuntimeState = JSON.parse(message.body);
      onTrainUpdate(trainState);
    });
  };

  client.activate();
  return client;
}
```

---

## 8. Common Gotchas & Best Practices

1. **Authentication Headers**:
   - `GET /api/v1/trains` and `GET /api/v1/stations` are **public**. No token required.
   - `POST /api/v1/trains/**` requires `ROLE_ADMIN` or `ROLE_OPERATOR`.
   - `POST /api/v1/bookings/**` requires authenticated user JWT.
2. **Case Insensitivity**:
   - You can send `origin="mmct"`, `origin="MMCT"`, or `origin="Mumbai"`. The backend normalizes it automatically.
3. **Empty Coach & Inventory Guard**:
   - Always use `rakeTemplateCode` when creating trains (e.g. `VANDE_BHARAT_16`, `RAJDHANI_LHB_22`) so that coaches and rolling inventories are generated in the same transaction.
4. **WebSocket Headers**:
   - Gateway strips the `Origin` header on `/ws-notify` and `/ws/simulation` to prevent dual CORS issues. You do not need to configure origin headers in your browser client.
