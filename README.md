# Secure Finance Tracker (Decoy)

A high-end, dual-state Android and Web application that disguises a powerful financial dashboard behind a functional Clock/Utility interface.

## 🚀 Key Features

- **Stealth Mode**: A fully functional Clock app that reveals a secret financial tracker upon a specific interaction.
- **Financial Dashboard**: Premium UI for tracking expenses, income, and financial health.
- **Multi-Platform**:
  - **Android App**: Built with Kotlin and Jetpack Compose.
  - **Web Dashboard**: Built with React, Vite, and Shadcn UI.
  - **Backend**: FastAPI with SQLite/CSV data persistence.
- **Secure Storage**: Encrypted local storage and Supabase integration for cloud sync.
- **Intruder Alerts**: Silent front-camera capture on failed authentication.
- **SMS Parsing**: Automatic transaction detection from bank SMS notifications.

## 🛠️ Technology Stack

- **Frontend**: React, TypeScript, Tailwind CSS, Shadcn UI
- **Mobile**: Kotlin, Jetpack Compose, Material 3
- **Backend**: Python, FastAPI
- **Database**: SQLite, CSV (for demo data), Supabase (Auth)

## 📦 Getting Started

### Web Dashboard
1. `npm install`
2. `npm run dev`

### Backend
1. `cd backend`
2. `pip install -r requirements.txt`
3. `python api.py`

### Android App
1. Open the `android_app` folder in Android Studio.
2. Build and run on an emulator or physical device.

## 📄 License

This project is for demonstration purposes.