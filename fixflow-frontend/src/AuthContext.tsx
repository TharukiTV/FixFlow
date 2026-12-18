import {useCallback, useEffect, useMemo, useState, startTransition} from 'react'
import type {ReactNode} from 'react'
import {csrfHeaders} from './api'
import {AuthContext} from './auth-context'
import type {Profile, Role} from './auth-context'

function parseProfile(value: unknown): Profile {
  if (!value || typeof value !== 'object') throw new Error('The backend returned an invalid user profile.')
  const profile = value as Record<string, unknown>
  const role = profile.role
  const roles = Array.isArray(profile.roles) ? profile.roles : [role]
  const validRoles = roles.filter((item): item is Role =>
    item === 'USER' || item === 'ADMIN' || item === 'TECHNICIAN')
  const email = profile.email
  const name = profile.displayName ?? profile.name
  if (typeof email !== 'string' || typeof name !== 'string' || !validRoles.length
      || typeof profile.id !== 'string') {
    throw new Error('The backend returned an incomplete user profile.')
  }
  const selectedRole = validRoles[0]
  return {
    id: profile.id,
    displayName: name,
    email,
    roles: validRoles,
    name,
    role: selectedRole,
  }
}

export function AuthProvider({children}: {children: ReactNode}) {
  const [user, setUser] = useState<Profile | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const refresh = useCallback(async () => {
    const response = await fetch('/api/auth/me', {
      credentials: 'include',
      signal: AbortSignal.timeout(15000),
    })
    if (response.status === 401) {
      return
    }
    if (!response.ok) throw new Error('Cannot connect to FixFlow. Check that the backend is running.')
    const profile = parseProfile(await response.json())
    startTransition(() => setUser(profile))
  }, [])

  useEffect(() => {
    let active = true
    refresh().catch((requestError: unknown) => {
      if (active) setError(requestError instanceof Error ? requestError.message : 'Could not load your session.')
    }).finally(() => {
      if (active) startTransition(() => setLoading(false))
    })

    function sessionExpired() {
      setUser(null)
      setError('Your session expired. Please sign in again.')
    }
    window.addEventListener('session-expired', sessionExpired)
    return () => {
      active = false
      window.removeEventListener('session-expired', sessionExpired)
    }
  }, [refresh])

  const signIn = useCallback(() => {
    window.location.assign('http://localhost:8080/oauth2/authorization/asgardeo')
  }, [])

  const logout = useCallback(async () => {
    const response = await fetch('/api/auth/logout', {
      method: 'POST',
      credentials: 'include',
      headers: await csrfHeaders(),
      signal: AbortSignal.timeout(15000),
    })
    if (!response.ok) throw new Error('Could not sign out. Please retry.')
    setUser(null)
    setError('')
    window.location.replace('/')
  }, [])

  const value = useMemo(() => ({user, loading, error, logout, signIn}),
    [user, loading, error, logout, signIn])
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
