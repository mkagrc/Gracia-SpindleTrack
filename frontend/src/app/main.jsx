import React from 'react';
import ReactDOM from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import App from '@app/App.jsx';
import { AuthProvider } from '@shared/services/AuthContext.jsx';
import ErrorBoundary from '@shared/components/ErrorBoundary.jsx';
import '@shared/styles/index.css';
import '@features/customer/styles/customerDashboard.css';
import 'leaflet/dist/leaflet.css';

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <ErrorBoundary>
      <BrowserRouter>
        <AuthProvider>
          <App />
        </AuthProvider>
      </BrowserRouter>
    </ErrorBoundary>
  </React.StrictMode>,
);
