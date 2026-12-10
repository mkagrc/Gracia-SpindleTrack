import { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import {
  createUserWithEmailAndPassword,
  EmailAuthProvider,
  onAuthStateChanged,
  reload as reloadFirebaseUser,
  reauthenticateWithCredential,
  sendEmailVerification,
  sendPasswordResetEmail,
  signInWithEmailAndPassword,
  signInWithPopup,
  signOut as firebaseSignOut,
  updatePassword,
  updateProfile as updateFirebaseProfile,
} from 'firebase/auth';
import { onDisconnect, ref, serverTimestamp, set } from 'firebase/database';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { auth, database, firebaseConfigReady, googleProvider } from '@shared/services/firebase.js';
import { createPresenceHeartbeatManager, startPresenceHeartbeat } from '@shared/services/presenceHeartbeat.js';
import {
  VERIFY_BEFORE_SIGNIN_MESSAGE,
  createEmailAccountWithVerification,
  isPasswordProviderUser,
  resendVerificationForPasswordUser,
  signInEmailWithVerification,
} from '@shared/services/emailVerificationAuth.js';
import { changePassword, sendPasswordReset } from '@shared/services/passwordAuth.js';
import {
  clearPendingProfile,
  readPendingProfile,
  savePendingProfile,
} from '@shared/utils/pendingProfile.js';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [firebaseUser, setFirebaseUser] = useState(null);
  const [session, setSession] = useState(null);
  const [loading, setLoading] = useState(true);
  const [sessionError, setSessionError] = useState('');
  const inFlight = useRef(new Map());
  const sessionUid = useRef(null);
  const authActionInFlight = useRef(0);
  const presenceHeartbeat = useRef(null);
  if (!presenceHeartbeat.current) presenceHeartbeat.current = createPresenceHeartbeatManager(startPresenceHeartbeat);

  const syncSession = useCallback((user) => {
    if (!user) return Promise.reject(new Error('Sign in before continuing.'));
    if (!user.emailVerified) {
      const error = new Error(VERIFY_BEFORE_SIGNIN_MESSAGE);
      error.code = 'auth/email-not-verified';
      setSession(null);
      setSessionError(error.message);
      return Promise.reject(error);
    }

    const existing = inFlight.current.get(user.uid);
    if (existing) return existing;

    const request = api.post('/api/auth/session', null, { timeout: 20000 })
      .then(async ({ data }) => {
        let next = data;
        const pending = readPendingProfile(user.uid);
        if (pending) {
          try {
            const { data: saved } = await api.put('/api/me/profile', pending);
            clearPendingProfile(user.uid);
            next = {
              ...data,
              fullName: saved?.fullName || data.fullName,
              latitude: saved?.latitude ?? data.latitude,
              longitude: saved?.longitude ?? data.longitude,
            };
          } catch {
            // Keep the draft; sign-in still succeeds and the profile page can save it.
          }
        }
        sessionUid.current = user.uid;
        setSession(next);
        setSessionError('');
        return next;
      })
      .catch((error) => {
        sessionUid.current = null;
        const message = apiErrorMessage(error, 'Could not establish your account session.');
        setSession(null);
        setSessionError(message);
        throw new Error(message);
      })
      .finally(() => inFlight.current.delete(user.uid));

    inFlight.current.set(user.uid, request);
    return request;
  }, []);

  useEffect(() => onAuthStateChanged(auth, (user) => {
    setFirebaseUser(user);
    if (!user || sessionUid.current !== user.uid) {
      sessionUid.current = null;
      setSession(null);
    }
    if (!user) {
      setSessionError('');
      setLoading(false);
      return;
    }
    if (!user.emailVerified) {
      setSession(null);
      if (authActionInFlight.current === 0) {
        setSessionError(VERIFY_BEFORE_SIGNIN_MESSAGE);
        if (isPasswordProviderUser(user)) {
          void firebaseSignOut(auth);
        }
      }
      setLoading(false);
      return;
    }
    setLoading(true);
    syncSession(user).catch(() => {}).finally(() => setLoading(false));
  }), [syncSession]);

  useEffect(() => {
    if (!loading) return undefined;
    const timer = window.setTimeout(() => {
      setLoading(false);
      setSessionError((current) => current || 'Checking your account is taking longer than expected. Refresh the page to try again.');
    }, 15000);
    return () => window.clearTimeout(timer);
  }, [loading]);

  useEffect(() => {
    if (!firebaseUser || !session || sessionUid.current !== firebaseUser.uid) return undefined;
    const options = {
      database,
      user: firebaseUser,
      session,
      ref,
      onDisconnect,
      serverTimestamp,
      set,
    };
    void presenceHeartbeat.current.switchTo(options);
    return () => {
      void presenceHeartbeat.current.stop();
    };
  }, [firebaseUser, session]);

  const withAuthAction = async (work) => {
    authActionInFlight.current += 1;
    try {
      return await work();
    } finally {
      authActionInFlight.current = Math.max(0, authActionInFlight.current - 1);
    }
  };

  const signInGoogle = async () => {
    if (!firebaseConfigReady) throw new Error('Firebase frontend configuration is incomplete.');
    const result = await signInWithPopup(auth, googleProvider);
    return syncSession(result.user);
  };

  const signInEmail = async (email, password) => {
    if (!firebaseConfigReady) throw new Error('Firebase frontend configuration is incomplete.');
    return withAuthAction(() => signInEmailWithVerification({
      email,
      password,
      signIn: (addr, pass) => signInWithEmailAndPassword(auth, addr, pass),
      signOutUser: () => firebaseSignOut(auth),
      syncSession,
    }));
  };

  const createEmailAccount = async (email, password, profile) => {
    if (!firebaseConfigReady) throw new Error('Firebase frontend configuration is incomplete.');
    return withAuthAction(() => createEmailAccountWithVerification({
      email,
      password,
      createUser: (addr, pass) => createUserWithEmailAndPassword(auth, addr, pass),
      onUserCreated: async (user) => {
        if (!profile) return;
        savePendingProfile(user.uid, profile);
        try {
          await updateFirebaseProfile(user, { displayName: profile.fullName });
        } catch {
          // The backend display name is still saved after the first verified sign-in.
        }
      },
      sendVerification: (user) => sendEmailVerification(user),
      signOutUser: () => firebaseSignOut(auth),
    }));
  };

  const resendEmailVerification = async (email, password) => {
    if (!firebaseConfigReady) throw new Error('Firebase frontend configuration is incomplete.');
    return withAuthAction(() => resendVerificationForPasswordUser({
      email,
      password,
      signIn: (addr, pass) => signInWithEmailAndPassword(auth, addr, pass),
      reloadUser: (user) => reloadFirebaseUser(user),
      sendVerification: (user) => sendEmailVerification(user),
      signOutUser: () => firebaseSignOut(auth),
    }));
  };

  const sendPasswordResetLink = async (email) => {
    if (!firebaseConfigReady) throw new Error('Firebase frontend configuration is incomplete.');
    return sendPasswordReset({
      email,
      sendReset: (address) => sendPasswordResetEmail(auth, address),
    });
  };

  const changeEmailPassword = async (currentPassword, newPassword) => {
    if (!firebaseConfigReady || !firebaseUser) throw new Error('Sign in before continuing.');
    return withAuthAction(() => changePassword({
      user: firebaseUser,
      currentPassword,
      newPassword,
      reauthenticate: (user, password) => reauthenticateWithCredential(
        user,
        EmailAuthProvider.credential(user.email, password),
      ),
      update: (user, password) => updatePassword(user, password),
    }));
  };

  const reauthenticateAccount = async (password) => {
    if (!firebaseConfigReady || !firebaseUser) throw new Error('Sign in before continuing.');
    return withAuthAction(() => reauthenticateWithCredential(
      firebaseUser,
      EmailAuthProvider.credential(firebaseUser.email, password),
    ));
  };

  const signOut = async () => {
    if (presenceHeartbeat.current) await presenceHeartbeat.current.stop();
    await firebaseSignOut(auth);
  };
  const clearSessionError = () => setSessionError('');

  return (
    <AuthContext.Provider value={{
      firebaseUser,
      session,
      loading,
      sessionError,
      signInGoogle,
      signInEmail,
      createEmailAccount,
      resendEmailVerification,
      sendPasswordResetLink,
      changeEmailPassword,
      reauthenticateAccount,
      signOut,
      syncSession,
      clearSessionError,
    }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used within AuthProvider.');
  return context;
}
