/**
 * 认证相关 API
 */

import { apiCall } from './client'

export interface LoginParams {
  username: string
  password: string
}

export interface RegisterParams {
  username: string
  password: string
  audience?: 'INTERNAL' | 'PUBLIC'
}

export interface UserInfo {
  id: number
  username: string
  displayName: string
  avatarUrl: string | null
  audience?: 'INTERNAL' | 'PUBLIC' | string
}

export interface MeInfo {
  id: number
  username: string
  displayName: string
  avatarUrl: string | null
  email: string | null
  phone: string | null
  level: number
  exp: number
  winCount: number
  loseCount: number
  drawCount: number
  money: number
  points: number
  audience?: 'INTERNAL' | 'PUBLIC' | string
  portraitCreator?: boolean
  tutorialStep?: string
}

export interface AuthResult {
  token: string
  refreshToken: string
  user: UserInfo
}

export async function login(params: LoginParams): Promise<AuthResult> {
  return apiCall('/auth/login', { method: 'POST', body: params })
}

export async function register(params: RegisterParams): Promise<AuthResult> {
  return apiCall('/auth/register', { method: 'POST', body: params })
}

export async function refreshAuth(refreshToken: string): Promise<AuthResult> {
  return apiCall('/auth/refresh', {
    method: 'POST',
    body: { refreshToken },
  })
}

export async function logout(): Promise<void> {
  return apiCall('/auth/logout', {
    method: 'POST',
    body: { refreshToken: localStorage.getItem('refreshToken') || '' },
  })
}

export async function getMe(): Promise<MeInfo> {
  return apiCall('/auth/me', { method: 'GET' })
}

export async function saveTutorialStep(step: string): Promise<void> {
  return apiCall('/auth/tutorial', { method: 'PUT', body: { step } })
}

export interface ChangePasswordParams {
  username: string
  oldPassword: string
  newPassword: string
  confirmPassword: string
}

export async function changePassword(params: ChangePasswordParams): Promise<void> {
  return apiCall('/auth/change-password', { method: 'POST', body: params })
}
