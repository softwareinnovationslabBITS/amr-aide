// Author: vishrut.bhushan
// LocalStorage persistence helpers for auth session

const STORAGE_KEYS = {
  TOKEN: 'authToken',
  USER: 'authUser',
  EXPIRY: 'tokenExpiry',
};

/** Persists auth token, user, and computed expiry to localStorage. */
export const saveAuth = (token: string, user: any, expiresIn: number) => {
  const expiry = Date.now() + expiresIn * 1000;
  localStorage.setItem(STORAGE_KEYS.TOKEN, token);
  localStorage.setItem(STORAGE_KEYS.USER, JSON.stringify(user));
  localStorage.setItem(STORAGE_KEYS.EXPIRY, expiry.toString());
};

/** Loads and validates auth session from localStorage; returns null if expired. */
export const loadAuth = () => {
  try {
    const token = localStorage.getItem(STORAGE_KEYS.TOKEN);
    const userStr = localStorage.getItem(STORAGE_KEYS.USER);
    const expiryStr = localStorage.getItem(STORAGE_KEYS.EXPIRY);

    if (!token || !userStr || !expiryStr) return null;

    const expiry = parseInt(expiryStr, 10);
    if (!Number.isFinite(expiry) || Date.now() > expiry) {
      clearAuth();
      return null;
    }

    const user = JSON.parse(userStr);
    if (!user || typeof user !== 'object') {
      clearAuth();
      return null;
    }

    return {
      token,
      user,
      expiry,
    };
  } catch {
    clearAuth();
    return null;
  }
};

/** Removes all auth data from localStorage. */
export const clearAuth = () => {
  localStorage.removeItem(STORAGE_KEYS.TOKEN);
  localStorage.removeItem(STORAGE_KEYS.USER);
  localStorage.removeItem(STORAGE_KEYS.EXPIRY);
};

/** Retrieves the stored auth token. */
export const getToken = (): string | null => {
  return localStorage.getItem(STORAGE_KEYS.TOKEN);
};

/** Retrieves and parses the stored user object. */
export const getUser = () => {
  const userStr = localStorage.getItem(STORAGE_KEYS.USER);
  return userStr ? JSON.parse(userStr) : null;
};
