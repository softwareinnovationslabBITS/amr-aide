// Author: vishrut.bhushan
// Admin user CRUD API service


import { API_ENDPOINTS } from '../config/api';
import { apiFetch, getAuthHeaders } from '../utils/apiClient';
import { getToken } from '../utils/storage';
import type { User } from '../types/admin';

export const userManagementService = {
  /**
   * Fetch all users from the system
   */
  async fetchUsers(): Promise<User[]> {
    const token = getToken();
    const response = await apiFetch(API_ENDPOINTS.USERS, {
      method: 'GET',
      headers: getAuthHeaders(token || ''),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Failed to fetch users' }));
      throw new Error(error.message || 'Failed to fetch users');
    }

    return response.json();
  },

  /**
   * Promote a user to ADMIN role
   */
  async promoteUser(userId: number): Promise<User> {
    const token = getToken();
    const response = await apiFetch(`${API_ENDPOINTS.USERS}/${userId}/promote`, {
      method: 'PUT',
      headers: getAuthHeaders(token || ''),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Failed to promote user' }));
      throw new Error(error.message || 'Failed to promote user');
    }

    return response.json();
  },

  /**
   * Delete a user from the system
   */
  async deleteUser(userId: number): Promise<void> {
    const token = getToken();
    const response = await apiFetch(`${API_ENDPOINTS.USERS}/${userId}`, {
      method: 'DELETE',
      headers: getAuthHeaders(token || ''),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Failed to delete user' }));
      throw new Error(error.message || 'Failed to delete user');
    }
  },

  /**
   * Activate a user account
   */
  async activateUser(userId: number): Promise<User> {
    const token = getToken();
    const response = await apiFetch(`${API_ENDPOINTS.USERS}/${userId}/activate`, {
      method: 'PUT',
      headers: getAuthHeaders(token || ''),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Failed to activate user' }));
      throw new Error(error.message || 'Failed to activate user');
    }

    return response.json();
  },

  /**
   * Inactivate a user account
   */
  async inactivateUser(userId: number): Promise<User> {
    const token = getToken();
    const response = await apiFetch(`${API_ENDPOINTS.USERS}/${userId}/inactivate`, {
      method: 'PUT',
      headers: getAuthHeaders(token || ''),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Failed to inactivate user' }));
      throw new Error(error.message || 'Failed to inactivate user');
    }

    return response.json();
  },
};
