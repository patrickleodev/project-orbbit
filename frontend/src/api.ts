const API_URL = import.meta.env.VITE_API_URL || '/api'

export type PublicProfile = {
  username: string
  displayName: string
  bio: string
  avatarColor: string
  createdAt: string
}

export type FriendRequest = {
  profile: PublicProfile
  createdAt: string
}

export type FriendOverview = {
  friends: PublicProfile[]
  incomingRequests: FriendRequest[]
  outgoingRequests: FriendRequest[]
}

export type FriendshipState = {
  status: 'none' | 'self' | 'incoming' | 'outgoing' | 'friends'
}

export type PrivateMessage = {
  id: string
  senderUsername: string
  senderDisplayName: string
  recipientUsername: string
  content: string
  sentAt: string
}

export type TopicCallout = {
  id: string
  label: string
  description: string
  x: number
  y: number
  createdBy: string | null
  createdAt: string
}

export type TableImage = {
  id: string
  fileName: string
  contentType: string
  imageUrl: string
  createdBy: string | null
  createdAt: string
  callouts: TopicCallout[]
}

export type TableMediaSnapshot = {
  images: TableImage[]
}

async function readResponse<T>(response: Response): Promise<T | null> {
  if (response.status === 204) {
    return null
  }
  if (!response.ok) {
    const body = await response.json().catch(() => null) as { detail?: string; message?: string } | null
    throw new Error(body?.detail || body?.message || `Request failed (${response.status}).`)
  }
  return response.json() as Promise<T>
}

export async function apiGet<T>(path: string, init?: RequestInit): Promise<T | null> {
  const response = await fetch(`${API_URL}${path}`, { ...init, credentials: 'include' })
  return readResponse<T>(response)
}

export async function apiMutate<T>(
  path: string,
  method: 'POST' | 'PATCH' | 'DELETE',
  body?: object,
): Promise<T | null> {
  const csrfResponse = await fetch(`${API_URL}/auth/csrf`, { credentials: 'include' })
  const csrf = await readResponse<{ headerName: string; token: string }>(csrfResponse)
  if (!csrf) {
    throw new Error('Could not get a security token. Please try again.')
  }

  const response = await fetch(`${API_URL}${path}`, {
    method,
    credentials: 'include',
    headers: {
      'Content-Type': 'application/json',
      [csrf.headerName]: csrf.token,
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  return readResponse<T>(response)
}

export async function apiUpload<T>(path: string, formData: FormData): Promise<T | null> {
  const csrfResponse = await fetch(`${API_URL}/auth/csrf`, { credentials: 'include' })
  const csrf = await readResponse<{ headerName: string; token: string }>(csrfResponse)
  if (!csrf) {
    throw new Error('Could not get a security token. Please try again.')
  }

  const response = await fetch(`${API_URL}${path}`, {
    method: 'POST',
    credentials: 'include',
    headers: { [csrf.headerName]: csrf.token },
    body: formData,
  })
  return readResponse<T>(response)
}
