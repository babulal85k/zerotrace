import { initializeApp } from "firebase/app";
import { getAuth } from "firebase/auth";

const firebaseConfig = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY || "AIzaSyAjvlsK4RHk-AT0q3Bd_HXEuLrFpyggpc0",
  authDomain: import.meta.env.VITE_FIREBASE_AUTH_DOMAIN || "connect-cd680.firebaseapp.com",
  databaseURL: "https://connect-cd680-default-rtdb.asia-southeast1.firebasedatabase.app",
  projectId: "connect-cd680",
  storageBucket: "connect-cd680.firebasestorage.app",
  messagingSenderId: "143403177530",
  appId: import.meta.env.VITE_FIREBASE_WEB_APP_ID || "1:143403177530:android:bf75981e118d66269bc703"
};

export const firebaseApp = initializeApp(firebaseConfig);
export const auth = getAuth(firebaseApp);

export const FUNCTIONS_BASE_URL = (
  import.meta.env.VITE_FUNCTIONS_BASE_URL ||
  "https://asia-southeast1-connect-cd680.cloudfunctions.net"
).replace(/\/+$/, "");
