import {createContext} from 'react'

export type Role = 'USER' | 'ADMIN' | 'TECHNICIAN'
export interface Profile {
  id: string
  displayName: string
  email: string
  roles: Role[]
  name: string
  role: Role
}

export interface AuthContextValue {
  user: Profile | null
  loading: boolean
  error: string
  logout: () => Promise<void>
  signIn: () => void
}

export const AuthContext = createContext<AuthContextValue | null>(null)
