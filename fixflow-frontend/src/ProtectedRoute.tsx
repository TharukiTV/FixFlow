import type {ReactNode} from 'react'
import type {Role} from './auth-context'
import {useAuth} from './useAuth'

const authErrors: Record<string, string> = {
  no_role_assigned: 'Your account does not have a FixFlow role yet. Contact an administrator.',
  account_link_required: 'Your account could not be linked. Contact an administrator.',
  login_failed: 'Sign-in failed. Please try again.',
}

export default function ProtectedRoute({allowedRoles, children}: {
  allowedRoles: Role[]
  children: ReactNode
}) {
  const {user, loading, error, signIn} = useAuth()
  if (loading) return <main className="empty" role="status">Checking your session...</main>
  if (!user) {
    const code = new URLSearchParams(window.location.search).get('authError') || ''
    const message = authErrors[code] || error
    return <main className="auth-layout">
      <div className="auth-intro">
        <div className="brand"><span className="brand-icon">F</span>FixFlow</div>
        <h1>A better space starts with you.</h1>
        <p className="muted">Report a problem, follow its progress, and keep your maintenance requests in one workspace.</p>
      </div>
      <section className="panel auth-card">
        <div className="eyebrow">YOUR MAINTENANCE WORKSPACE</div>
        <h2>Welcome to FixFlow</h2>
        <p className="muted">Sign in securely with your organization account.</p>
        {message && <p className="feedback error" role="alert">{message}</p>}
        <button className="primary wide" onClick={signIn}>Sign in with Choreo Identity</button>
      </section>
    </main>
  }
  if (!allowedRoles.includes(user.role)) {
    return <main className="empty">
      <h1>Not authorised</h1>
      <p>Your account does not have permission to view this workspace.</p>
    </main>
  }
  return children
}
