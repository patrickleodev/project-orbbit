import { useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { apiGet, apiMutate, type FriendshipState, type PublicProfile } from './api'

type AuthPageProps = {
  mode: 'login' | 'register'
}

export function AuthPage({ mode }: AuthPageProps) {
  const navigate = useNavigate()
  const [username, setUsername] = useState('')
  const [displayName, setDisplayName] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')
    setSubmitting(true)
    try {
      await apiMutate<PublicProfile>(
        `/auth/${mode}`,
        'POST',
        mode === 'register' ? { username, displayName, password } : { username, password },
      )
      navigate('/')
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Could not authenticate.')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <main className="app-shell account-page">
      <header className="topbar">
        <Link className="brand" to="/" aria-label="Orbbit home">
          <span className="brand-mark" aria-hidden="true">o</span>
          <span>orbbit</span>
        </Link>
        <Link className="back-link" to="/">Explore rooms</Link>
      </header>
      <section className="account-card">
        <p className="eyebrow">YOUR ORBBIT ACCOUNT</p>
        <h1>{mode === 'register' ? 'Create your account.' : 'Welcome back.'}</h1>
        <p className="welcome-copy">
          {mode === 'register'
            ? 'Choose a username for your public profile.'
            : 'Sign in to use your profile in the rooms.'}
        </p>
        <form className="account-form" onSubmit={submit}>
          <label htmlFor="account-username">Username</label>
          <input
            id="account-username"
            autoComplete="username"
            minLength={3}
            maxLength={24}
            pattern="[A-Za-z0-9_]{3,24}"
            required
            value={username}
            onChange={(event) => setUsername(event.target.value)}
          />
          {mode === 'register' && (
            <>
              <label htmlFor="account-display-name">Display name</label>
              <input
                id="account-display-name"
                autoComplete="nickname"
                maxLength={32}
                required
                value={displayName}
                onChange={(event) => setDisplayName(event.target.value)}
              />
            </>
          )}
          <label htmlFor="account-password">Password</label>
          <input
            id="account-password"
            type="password"
            autoComplete={mode === 'register' ? 'new-password' : 'current-password'}
            minLength={8}
            maxLength={72}
            required
            value={password}
            onChange={(event) => setPassword(event.target.value)}
          />
          {error && <p className="error-message" role="alert">{error}</p>}
          <button type="submit" disabled={submitting}>
            {submitting ? 'Please wait…' : mode === 'register' ? 'Create account' : 'Log in'}
          </button>
        </form>
        <p className="account-switch">
          {mode === 'register' ? 'Already have an account?' : 'New to Orbbit?'}{' '}
          <Link to={mode === 'register' ? '/login' : '/register'}>
            {mode === 'register' ? 'Log in' : 'Create an account'}
          </Link>
        </p>
        <p className="account-note">No email is required for this early account flow.</p>
      </section>
    </main>
  )
}

export function ProfilePage({ username: routeUsername }: { username?: string }) {
  const { username: paramUsername = '' } = useParams()
  const username = routeUsername ?? paramUsername
  const navigate = useNavigate()
  const [profile, setProfile] = useState<PublicProfile | null>(null)
  const [currentUser, setCurrentUser] = useState<PublicProfile | null>(null)
  const [loadedUsername, setLoadedUsername] = useState<string | null>(null)
  const [editing, setEditing] = useState(false)
  const [displayName, setDisplayName] = useState('')
  const [bio, setBio] = useState('')
  const [error, setError] = useState('')
  const [friendshipState, setFriendshipState] = useState<FriendshipState | null>(null)
  const [friendshipForUsername, setFriendshipForUsername] = useState('')
  const [friendshipLoading, setFriendshipLoading] = useState(false)

  useEffect(() => {
    let active = true
    Promise.all([
      apiGet<PublicProfile>(`/profiles/${encodeURIComponent(username)}`),
      apiGet<PublicProfile>('/auth/me'),
    ]).then(([publicProfile, signedInUser]) => {
      if (!active) return
      setProfile(publicProfile)
      setCurrentUser(signedInUser)
      setDisplayName(publicProfile?.displayName ?? '')
      setBio(publicProfile?.bio ?? '')
      setError('')
      setLoadedUsername(username)
    }).catch((cause: unknown) => {
      if (active) {
        setError(cause instanceof Error ? cause.message : 'Could not load this profile.')
        setLoadedUsername(username)
      }
    })
    return () => { active = false }
  }, [username])

  useEffect(() => {
    let active = true
    if (!currentUser || currentUser.username === username) return () => { active = false }

    apiGet<FriendshipState>(`/friends/with/${encodeURIComponent(username)}`)
      .then((state) => {
        if (active) {
          setFriendshipState(state)
          setFriendshipForUsername(username)
        }
      })
      .catch((cause: unknown) => {
        if (active) {
          setError(cause instanceof Error ? cause.message : 'Could not load friendship status.')
        }
      })
    return () => { active = false }
  }, [currentUser, username])

  async function saveProfile(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')
    try {
      const updatedProfile = await apiMutate<PublicProfile>('/profiles/me', 'PATCH', { displayName, bio })
      if (updatedProfile) {
        setProfile(updatedProfile)
        setDisplayName(updatedProfile.displayName)
        setBio(updatedProfile.bio)
        setEditing(false)
      }
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Could not save your profile.')
    }
  }

  async function updateFriendship(path: string, method: 'POST' | 'DELETE') {
    setFriendshipLoading(true)
    setError('')
    try {
      const state = await apiMutate<FriendshipState>(path, method)
      if (state) {
        setFriendshipState(state)
        setFriendshipForUsername(username)
      }
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Could not update this friendship.')
    } finally {
      setFriendshipLoading(false)
    }
  }

  const activeFriendshipState = friendshipForUsername === username ? friendshipState : null

  return (
    <main className="app-shell account-page">
      <header className="topbar">
        <Link className="brand" to="/" aria-label="Orbbit home">
          <span className="brand-mark" aria-hidden="true">o</span>
          <span>orbbit</span>
        </Link>
        <Link className="back-link" to="/">Explore rooms</Link>
      </header>
      {loadedUsername !== username ? (
        <p className="empty-rooms">Loading profile…</p>
      ) : profile ? (
        <section className="profile-card">
          <div className="profile-avatar" style={{ backgroundColor: profile.avatarColor }}>
            {profile.displayName.slice(0, 1).toUpperCase()}
          </div>
          <p className="eyebrow">ORBBIT PROFILE</p>
          <h1>{profile.displayName}</h1>
          <p className="profile-username">@{profile.username}</p>
          {editing ? (
            <form className="account-form profile-form" onSubmit={saveProfile}>
              <label htmlFor="profile-display-name">Display name</label>
              <input
                id="profile-display-name"
                maxLength={32}
                required
                value={displayName}
                onChange={(event) => setDisplayName(event.target.value)}
              />
              <label htmlFor="profile-bio">About</label>
              <textarea
                id="profile-bio"
                maxLength={240}
                rows={4}
                value={bio}
                onChange={(event) => setBio(event.target.value)}
              />
              <div className="profile-actions">
                <button type="submit">Save profile</button>
                <button type="button" className="secondary-button" onClick={() => setEditing(false)}>
                  Cancel
                </button>
              </div>
            </form>
          ) : (
            <>
              <p className="profile-bio">{profile.bio || 'This person has not added a bio yet.'}</p>
              {currentUser?.username === profile.username && (
                <button type="button" className="profile-edit-button" onClick={() => setEditing(true)}>
                  Edit profile
                </button>
              )}
              {currentUser && currentUser.username !== profile.username && (
                <div className="profile-actions social-profile-actions">
                  {activeFriendshipState?.status === 'none' && (
                    <button
                      type="button"
                      className="profile-edit-button"
                      disabled={friendshipLoading}
                      onClick={() => updateFriendship(`/friends/${encodeURIComponent(profile.username)}/requests`, 'POST')}
                    >
                      Send friend request
                    </button>
                  )}
                  {activeFriendshipState?.status === 'incoming' && (
                    <>
                      <button
                        type="button"
                        className="profile-edit-button"
                        disabled={friendshipLoading}
                        onClick={() => updateFriendship(`/friends/${encodeURIComponent(profile.username)}/accept`, 'POST')}
                      >
                        Accept request
                      </button>
                      <button
                        type="button"
                        className="secondary-button"
                        disabled={friendshipLoading}
                        onClick={() => updateFriendship(`/friends/${encodeURIComponent(profile.username)}/decline`, 'POST')}
                      >
                        Decline
                      </button>
                    </>
                  )}
                  {activeFriendshipState?.status === 'outgoing' && (
                    <span className="friendship-note">Friend request sent</span>
                  )}
                  {activeFriendshipState?.status === 'friends' && (
                    <>
                      <Link
                        className="profile-edit-button"
                        to={`/messages/${encodeURIComponent(profile.username)}`}
                      >
                        Message
                      </Link>
                      <button
                        type="button"
                        className="secondary-button"
                        disabled={friendshipLoading}
                        onClick={() => updateFriendship(`/friends/${encodeURIComponent(profile.username)}`, 'DELETE')}
                      >
                        Remove friend
                      </button>
                    </>
                  )}
                  {!activeFriendshipState && <span className="friendship-note">Loading friendship…</span>}
                </div>
              )}
            </>
          )}
          <p className="account-note">
            Member since {new Date(profile.createdAt).toLocaleDateString([], { year: 'numeric', month: 'long' })}
          </p>
        </section>
      ) : (
        <section className="profile-card">
          <h1>Profile not found.</h1>
          <button type="button" className="profile-edit-button" onClick={() => navigate('/')}>
            Back to rooms
          </button>
        </section>
      )}
      {error && <p className="error-message" role="alert">{error}</p>}
    </main>
  )
}

export function NotFoundPage() {
  return (
    <main className="app-shell account-page">
      <h1>Page not found.</h1>
      <Link to="/">Back to Orbbit</Link>
    </main>
  )
}
