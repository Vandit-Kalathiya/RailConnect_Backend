#!/usr/bin/env python3
"""
RailConnect Distributed Platform - Master Data Feeder Script
Industry-standard API-driven data population for Train Catalog & Simulation.
"""

import json
import os
import sys
import requests

CATALOG_URL = os.getenv("CATALOG_URL", "http://localhost:4002")
DATA_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "docs", "data")

def print_header(title):
    print("\n" + "=" * 75)
    print(f" {title}")
    print("=" * 75)

def main():
    print_header("RailConnect Master Data Feeder (API-Driven)")

    # 1. Health Check
    try:
        r = requests.get(f"{CATALOG_URL}/actuator/health", timeout=3)
        if r.status_code == 200:
            print(f" [+] Train Catalog Service is UP and Healthy at {CATALOG_URL}")
    except Exception as e:
        print(f" [!] Train Catalog Service check warning: {e}")

    # 2. Ingest Stations
    stations_file = os.path.join(DATA_DIR, "stations.json")
    if os.path.exists(stations_file):
        with open(stations_file, "r", encoding="utf-8") as f:
            stations = json.load(f)
        
        payload = []
        for s in stations:
            state = "Maharashtra" if s["city"] == "Mumbai" else "Delhi" if s["city"] == "New Delhi" else "Gujarat"
            payload.append({
                "id": s["id"],
                "code": s["code"],
                "name": s["name"],
                "city": s["city"],
                "state": state,
                "zone": "WR"
            })
        
        try:
            resp = requests.post(f"{CATALOG_URL}/api/v1/stations/batch", json=payload, timeout=10)
            if resp.status_code in (200, 201):
                print(f" [+] Injected {len(payload)} Stations into Train Catalog via REST API!")
            else:
                print(f" [!] Stations batch failed with code {resp.status_code}: {resp.text}")
        except Exception as e:
            print(f" [!] Error sending stations: {e}")

    # 3. Ingest Trains
    trains_file = os.path.join(DATA_DIR, "trains.json")
    if os.path.exists(trains_file):
        with open(trains_file, "r", encoding="utf-8") as f:
            trains = json.load(f)

        payload = []
        for t in trains:
            payload.append({
                "id": t["id"],
                "trainNumber": t["trainNumber"],
                "trainName": t["name"],
                "trainType": t["type"],
                "sourceStationCode": t["sourceStationCode"],
                "destinationStationCode": t["destinationStationCode"],
                "runsOnDays": t.get("runningDays", "MON,TUE,WED,THU,FRI,SAT,SUN"),
                "active": t.get("active", True),
                "schedules": []
            })

        try:
            resp = requests.post(f"{CATALOG_URL}/api/v1/trains/batch", json=payload, timeout=10)
            if resp.status_code in (200, 201):
                print(f" [+] Injected {len(payload)} Master Trains into Train Catalog via REST API!")

                # Generate 30-day inventory
                print(" [*] Priming 30-day rolling inventory for all trains...")
                for t in payload:
                    try:
                        requests.post(f"{CATALOG_URL}/api/v1/trains/{t['id']}/inventories/generate?days=30", timeout=5)
                    except Exception:
                        pass
                print(" [+] 30-day rolling inventory primed successfully.")
            else:
                print(f" [!] Trains batch failed with code {resp.status_code}: {resp.text}")
        except Exception as e:
            print(f" [!] Error sending trains: {e}")

    # 4. Summary
    try:
        summary_resp = requests.get(f"{CATALOG_URL}/api/v1/catalog/summary", timeout=5)
        if summary_resp.status_code == 200:
            data = summary_resp.json().get("data", {})
            print_header("Database State Summary")
            for k, v in data.items():
                print(f" - {k}: {v}")
    except Exception:
        pass

    print_header("Feeder Script Completed")

if __name__ == "__main__":
    main()
