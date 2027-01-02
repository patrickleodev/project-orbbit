import { Client, type StompSubscription } from '@stomp/stompjs'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router-dom'
import {
  apiGet,
  apiMutate,
  type FriendOverview,
  type FriendshipState,
  type PrivateMessage,
  type PublicProfile,
} from './api'

const WS_URL = import.meta.env.VITE_WS_URL
  || `${window.location.protocol === 'https:' ? 'wss:' : 'ws:'}//${window.location.host}/ws`

function mergeMessages(current: PrivateMessage[], incoming: PrivateMessage[]): PrivateMessage[] {
  const messagesById = new Map(current.map((message) => [message.id, message]))
  incoming.forEach((message) => messagesById.set(message.id, message))
  return [...messagesById.values()].sort((first, second) =>
    Date.parse(first.sentAt) - Date.parse(second.sentAt) || first.id.localeCompare(second.id),
  )
}

function ProfileLink({ profile }: { profile: PublicProfile }) {
  return (
    <Link className="social-profile-link" to={`/${profile.username}`}>
      <span className="social-avatar" style={{ backgroundColor: profile.avatarColor }}>
        {profile.displayName.slice(0, 1).toUpperCase()}
      </span>
      <span>
        <strong>{profile.displayName}</strong>
        <small>@{profile.username}</small>
      </span>
    </Link>
  )
}

export function FriendsPage() {
  const [overview, setOverview] = useState<FriendOverview | null>(null)
  const [signedIn, setSignedIn] = useState<boolean | null>(null)
  const [error, setError] = useState('')
  const [loadingAction, setLoadingAction] = useState('')

  function loadFriends(signal?: AbortSignal): Promise<void> {
    return apiGet<PublicProfile>('/auth/me', { signal }).then((user) => {
      if (!user) {
        setSignedIn(false)
        setOverview(null)
        return
      }
      setSignedIn(true)
      return apiGet<FriendOverview>('/friends', { signal }).then(setOverview)
    })
  }

  useEffect(() => {
    const controller = new AbortController()
    loadFriends(controller.signal).catch((cause: unknown) => {
      if (!controller.signal.aborted) {
        setError(cause instanceof Error ? cause.message : 'Could not load your friends.')
      }
    })
    return () => controller.abort()
  }, [])

  async function updateRelationship(path: string, method: 'POST' | 'DELETE') {
    setLoadingAction(path)
    setError('')
    try {
      await apiMutate<FriendshipState>(path, method)
      await loadFriends()
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Could not update this friendship.')
    } finally {
      setLoadingAction('')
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
      <section className="social-page">
        <p className="eyebrow">YOUR ORBBIT CIRCLE</p>
        <h1>Friends</h1>
        <p className="welcome-copy">Keep up with people you have met around Orbbit.</p>
        {signedIn === false ? (
          <div className="social-empty">
            <p>Sign in to manage friend requests and start private conversations.</p>
            <Link className="profile-edit-button" to="/login">Log in</Link>
          </div>
        ) : signedIn === null ? (
          <p className="empty-rooms">Loading your friends…</p>
        ) : (
          <div className="social-sections">
            <section className="social-section">
              <h2>Friend requests</h2>
              {overview?.incomingRequests.length ? (
                <ul className="social-list">
                  {overview.incomingRequests.map(({ profile }) => (
                    <li className="social-list-item" key={profile.username}>
                      <ProfileLink profile={profile} />
                      <div className="social-actions">
                        <button
                          type="button"
                          disabled={loadingAction !== ''}
                          onClick={() => updateRelationship(`/friends/${encodeURIComponent(profile.username)}/accept`, 'POST')}
                        >
                          Accept
                        </button>
                        <button
                          type="button"
                          className="secondary-button"
                          disabled={loadingAction !== ''}
                          onClick={() => updateRelationship(`/friends/${encodeURIComponent(profile.username)}/decline`, 'POST')}
                        >
                          Decline
                        </button>
                      </div>
                    </li>
                  ))}
                </ul>
              ) : (
                <p className="social-empty">No incoming requests right now.</p>
              )}
            </section>
            <section className="social-section">
              <h2>Your friends</h2>
              {overview?.friends.length ? (
                <ul className="social-list">
                  {overview.friends.map((profile) => (
                    <li className="social-list-item" key={profile.username}>
                      <ProfileLink profile={profile} />
                      <div className="social-actions">
                        <Link className="social-chat-link" to={`/messages/${encodeURIComponent(profile.username)}`}>
                          Message
                        </Link>
                        <button
                          type="button"
                          className="secondary-button"
                          disabled={loadingAction !== ''}
                          onClick={() => updateRelationship(`/friends/${encodeURIComponent(profile.username)}`, 'DELETE')}
                        >
                          Remove
                        </button>
                      </div>
                    </li>
                  ))}
                </ul>
              ) : (
                <p className="social-empty">Visit a profile to send a friend request.</p>
              )}
            </section>
            <section className="social-section">
              <h2>Sent requests</h2>
              {overview?.outgoingRequests.length ? (
                <ul className="social-list">
                  {overview.outgoingRequests.map(({ profile }) => (
                    <li className="social-list-item" key={profile.username}>
                      <ProfileLink profile={profile} />
                      <span className="friendship-note">Request sent</span>
                    </li>
                  ))}
                </ul>
              ) : (
                <p className="social-empty">No pending sent requests.</p>
              )}
            </section>
          </div>
        )}
        {error && <p className="error-message" role="alert">{error}</p>}
      </section>
    </main>
  )
}

export function PrivateChatPage() {
  const { username = '' } = useParams()
  const [currentUser, setCurrentUser] = useState<PublicProfile | null>(null)
  const [profile, setProfile] = useState<PublicProfile | null>(null)
  const [friendshipState, setFriendshipState] = useState<FriendshipState | null>(null)
  const [messages, setMessages] = useState<PrivateMessage[]>([])
  const [loadedUsername, setLoadedUsername] = useState('')
  const [friendshipForUsername, setFriendshipForUsername] = useState('')
  const [draft, setDraft] = useState('')
  const [connection, setConnection] = useState<'connecting' | 'connected' | 'reconnecting' | 'error'>('connecting')
  const [sending, setSending] = useState(false)
  const [error, setError] = useState('')
  const subscriptionRef = useRef<StompSubscription | null>(null)

  useEffect(() => {
    const controller = new AbortController()
    Promise.all([
      apiGet<PublicProfile>('/auth/me', { signal: controller.signal }),
      apiGet<PublicProfile>(`/profiles/${encodeURIComponent(username)}`, { signal: controller.signal }),
    ])
      .then(async ([user, otherProfile]) => {
        if (controller.signal.aborted) return
        setCurrentUser(user)
        setProfile(otherProfile)
        if (!user || !otherProfile) {
          setFriendshipState(null)
          setFriendshipForUsername(username)
          setLoadedUsername(username)
          return
        }

        const state = await apiGet<FriendshipState>(
          `/friends/with/${encodeURIComponent(username)}`,
          { signal: controller.signal },
        )
        if (controller.signal.aborted) return
        setFriendshipState(state)
        setFriendshipForUsername(username)
        if (state?.status === 'friends') {
          const history = await apiGet<PrivateMessage[]>(
            `/messages/${encodeURIComponent(username)}`,
            { signal: controller.signal },
          )
          if (!controller.signal.aborted) setMessages(history ?? [])
        }
        setLoadedUsername(username)
      })
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) {
          setError(cause instanceof Error ? cause.message : 'Could not load this conversation.')
          setLoadedUsername(username)
        }
      })

    return () => controller.abort()
  }, [username])

  useEffect(() => {
    if (!currentUser || !profile || friendshipForUsername !== username || friendshipState?.status !== 'friends') return

    const client = new Client({
      brokerURL: WS_URL,
      reconnectDelay: 5000,
      onConnect: () => {
        setConnection('connected')
        setError('')
        subscriptionRef.current = client.subscribe('/user/queue/private-messages', (frame) => {
          try {
            const incoming = JSON.parse(frame.body) as PrivateMessage
            const belongsToConversation = (
              incoming.senderUsername === currentUser.username
                && incoming.recipientUsername === profile.username
            ) || (
              incoming.senderUsername === profile.username
                && incoming.recipientUsername === currentUser.username
            )
            if (belongsToConversation) {
              setMessages((current) => mergeMessages(current, [incoming]))
            }
          } catch {
            setError('The chat server sent an unreadable message.')
          }
        })
        apiGet<PrivateMessage[]>(`/messages/${encodeURIComponent(profile.username)}`)
          .then((history) => {
            if (history) setMessages((current) => mergeMessages(current, history))
          })
          .catch((cause: unknown) => {
            setError(cause instanceof Error ? cause.message : 'Could not refresh chat history.')
          })
      },
      onWebSocketClose: () => {
        subscriptionRef.current = null
        setConnection('reconnecting')
      },
      onStompError: (frame) => {
        setConnection('error')
        setError(frame.headers.message || 'The chat server reported an error.')
      },
    })
    void client.activate()

    return () => {
      subscriptionRef.current = null
      void client.deactivate()
    }
  }, [currentUser, friendshipForUsername, friendshipState?.status, profile, username])

  async function sendMessage(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!draft.trim() || sending || friendshipState?.status !== 'friends') return
    setSending(true)
    setError('')
    try {
      const sent = await apiMutate<PrivateMessage>(
        `/messages/${encodeURIComponent(username)}`,
        'POST',
        { content: draft },
      )
      if (sent) setMessages((current) => mergeMessages(current, [sent]))
      setDraft('')
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Could not send this message.')
    } finally {
      setSending(false)
    }
  }

  const conversationMessages = loadedUsername === username ? messages : []
  const loading = loadedUsername !== username
  const displayProfile = loadedUsername === username ? profile : null
  const isFriend = friendshipForUsername === username && friendshipState?.status === 'friends'

  return (
    <main className="app-shell account-page">
      <header className="topbar">
        <Link className="brand" to="/" aria-label="Orbbit home">
          <span className="brand-mark" aria-hidden="true">o</span>
          <span>orbbit</span>
        </Link>
        <Link className="back-link" to="/friends">← Friends</Link>
      </header>
      <section className="private-chat-card">
        {displayProfile ? (
          <header className="private-chat-heading">
            <span className="social-avatar" style={{ backgroundColor: displayProfile.avatarColor }}>
              {displayProfile.displayName.slice(0, 1).toUpperCase()}
            </span>
            <div>
              <p className="eyebrow">PRIVATE CONVERSATION</p>
              <h1>{displayProfile.displayName}</h1>
              <Link to={`/${displayProfile.username}`}>@{displayProfile.username}</Link>
            </div>
            <span className={`connection connection--${connection}`} role="status">
              <span className="connection-dot" />
              {connection === 'connected' ? 'Live' : connection === 'error' ? 'Connection error' : 'Connecting'}
            </span>
          </header>
        ) : (
          <h1>Private conversation</h1>
        )}
        {loading ? (
          <p className="empty-rooms">Loading conversation…</p>
        ) : !currentUser ? (
          <div className="social-empty">
            <p>Log in to use private messages.</p>
            <Link className="profile-edit-button" to="/login">Log in</Link>
          </div>
        ) : !displayProfile ? (
          <p className="social-empty">Profile not found.</p>
        ) : !isFriend ? (
          <div className="social-empty">
            <p>Private messages are available after you become friends.</p>
            <Link to={`/${displayProfile.username}`}>View profile</Link>
          </div>
        ) : (
          <>
            <div className="private-chat-messages" aria-live="polite">
              {conversationMessages.length === 0 ? (
                <p className="empty-chat">Start a private conversation with {displayProfile.displayName}.</p>
              ) : conversationMessages.map((message) => {
                const ownMessage = message.senderUsername === currentUser.username
                return (
                  <article
                    className={`private-message ${ownMessage ? 'private-message--you' : ''}`}
                    key={message.id}
                  >
                    <p>{message.content}</p>
                    <time dateTime={message.sentAt}>
                      {new Date(message.sentAt).toLocaleString([], {
                        month: 'short',
                        day: 'numeric',
                        hour: '2-digit',
                        minute: '2-digit',
                      })}
                    </time>
                  </article>
                )
              })}
            </div>
            <form className="private-chat-composer" onSubmit={sendMessage}>
              <label className="visually-hidden" htmlFor="private-message">Message</label>
              <input
                id="private-message"
                maxLength={500}
                value={draft}
                onChange={(event) => setDraft(event.target.value)}
                placeholder="Write a private message…"
                autoComplete="off"
              />
              <button type="submit" disabled={!draft.trim() || sending}>
                {sending ? 'Sending…' : 'Send'}
              </button>
            </form>
            <p className="chat-note">The latest 100 saved messages are shown.</p>
          </>
        )}
        {loadedUsername === username && error && <p className="error-message" role="alert">{error}</p>}
      </section>
    </main>
  )
}
