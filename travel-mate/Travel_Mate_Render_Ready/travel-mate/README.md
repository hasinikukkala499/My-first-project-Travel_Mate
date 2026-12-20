# Travel Mate – Java Travel Management System

A college demonstration project using HTML, CSS, JavaScript and a Core Java HTTP server.

## Features
- Destination gallery and travel package suggestions
- User registration and login
- Trip planning
- Booking record notes (does not purchase tickets)
- Itinerary and profile

## Run locally (Windows)
1. Install JDK 17 or newer.
2. Open this `travel-mate` folder in VS Code.
3. Run `run.bat`, or use `javac Main.java` followed by `java Main`.
4. Open `http://localhost:8081`.

## Deploy on Render (Docker)
1. Push this folder, including `Dockerfile`, to a GitHub repository.
2. In Render, create **New + → Web Service** and connect the GitHub repository.
3. Choose **Docker** as the runtime. If the repository contains this project inside `travel-mate/`, set **Root Directory** to `travel-mate`.
4. Choose the Free instance if it is offered for your account/region, then create the service.
5. Render supplies the `PORT` environment variable; the Java server reads it automatically.

## Important data limitation
This demo stores users, trips, booking notes and itinerary entries in memory. They reset whenever the Java process restarts or the hosting service sleeps/restarts. This version does not use SQLite, MySQL, JDBC or text-file data storage. Do not use real personal information or real passwords for a public demonstration.

## Security and repository hygiene
Do not commit database files, compiled `.class` files, passwords, API keys or real user data. `.gitignore` excludes local database and compiled files from future Git commits; it does not remove files already committed to GitHub.
