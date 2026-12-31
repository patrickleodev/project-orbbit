import { Client } from '@stomp/stompjs'
import { useEffect, useRef, useState, type MouseEvent } from 'react'
import './App.css'

const ROOM_ID = 'study-lounge'
const WS_URL = import.meta.env.VITE_WS_URL || 'ws://localhost:8080/ws'
const AVATAR_COLORS = ['#d87c54', '#538d78', '#6278b9', '#b26b9c', '#c29743', '#4d91a3']

type Avatar = {
  id: string
  clientId: string
  displayName: string
  color: string
  x: number
  y: number
}

type Guest = Omit<Avatar, 'id'>

function createGuest(): Guest {
  const guestNumber = Math.floor(Math.random() * 900) + 100
  const color = AVATAR_COLORS[Math.floor(Math.random() * AVATAR_COLORS.length)]

  return {
    clientId: crypto.randomUUID(),
    displayName: `Guest ${guestNumber}`,
    color,
    x: Math.round((20 + Math.random() * 60) * 10) / 10,
    y: Math.round((20 + Math.random() * 60) * 10) / 10,
  }
}

function App() {
  const [guest] = useState(createGuest)
  const [avatars, setAvatars] = useState<Avatar[]>([])
  const [connection, setConnection] = useState<'connecting' | 'connected' | 'reconnecting' | 'error'>('connecting')
  const [error, setError] = useState('')
  const clientRef = useRef<Client | null>(null)

  useEffect(() => {
    const client = new Client({
      brokerURL: WS_URL,
      reconnectDelay: 5000,
      onConnect: () => {
        setConnection('connected')
        setError('')
        client.subscribe(`/topic/rooms/${ROOM_ID}`, (message) => {
          try {
            setAvatars(JSON.parse(message.body) as Avatar[])
          } catch {
            setError('The room server sent an unreadable update.')
          }
        })
        client.publish({
          destination: `/app/rooms/${ROOM_ID}/move`,
          body: JSON.stringify(guest),
        })
      },
      onWebSocketClose: () => {
        setConnection('reconnecting')
        setAvatars([])
      },
      onStompError: (frame) => {
        setConnection('error')
        setError(frame.headers.message || 'The room server reported an error.')
      },
    })

    clientRef.current = client
    void client.activate()

    return () => {
      clientRef.current = null
      void client.deactivate()
    }
  }, [guest])

  function moveAvatar(event: MouseEvent<HTMLDivElement>) {
    const client = clientRef.current
    if (!client?.connected) {
      setError('The room connection is not ready yet.')
      return
    }

    const bounds = event.currentTarget.getBoundingClientRect()
    const x = Math.max(0, Math.min(100, ((event.clientX - bounds.left) / bounds.width) * 100))
    const y = Math.max(0, Math.min(100, ((event.clientY - bounds.top) / bounds.height) * 100))

    setError('')
    client.publish({
      destination: `/app/rooms/${ROOM_ID}/move`,
      body: JSON.stringify({
        displayName: guest.displayName,
        clientId: guest.clientId,
        color: guest.color,
        x: Math.round(x * 10) / 10,
        y: Math.round(y * 10) / 10,
      }),
    })
  }

  const connectionLabel = {
    connecting: 'Connecting',
    connected: 'Live',
    reconnecting: 'Reconnecting',
    error: 'Connection error',
  }[connection]

  return (
    <main className="app-shell">
      <header className="topbar">
        <a className="brand" href="/" aria-label="Orbbit home">
          <span className="brand-mark" aria-hidden="true">o</span>
          <span>orbbit</span>
        </a>
        <div className={`connection connection--${connection}`} role="status">
          <span className="connection-dot" />
          {connectionLabel}
        </div>
      </header>

      <section className="welcome">
        <div>
          <p className="eyebrow">YOUR SHARED SPACE</p>
          <h1>Find your focus.</h1>
          <p className="welcome-copy">A little room to think, together.</p>
        </div>
        <div className="room-pill">
          <span className="room-pill-icon" aria-hidden="true">✳</span>
          Study lounge
        </div>
      </section>

      <section className="room-layout" aria-label="Study lounge">
        <div className="map-card">
          <div className="map-heading">
            <div>
              <p className="map-kicker">ROOM MAP</p>
              <h2>Study lounge</h2>
            </div>
            <span className="people-count">
              <span className="people-icon" aria-hidden="true">◉</span>
              {avatars.length} {avatars.length === 1 ? 'guest' : 'guests'}
            </span>
          </div>

          <div className="room-map" onClick={moveAvatar} aria-label="Room map. Click to move your avatar.">
            <div className="map-window" aria-hidden="true"><span /><span /><span /></div>
            <div className="map-plant map-plant--left" aria-hidden="true">✳</div>
            <div className="map-plant map-plant--right" aria-hidden="true">✿</div>
            <div className="map-rug" aria-hidden="true" />
            <div className="map-center-label" aria-hidden="true">
              <span>✦</span>
              <span>make yourself at home</span>
            </div>
            {avatars.map((avatar) => (
              <button
                type="button"
                key={avatar.id}
                className={`avatar ${avatar.clientId === guest.clientId ? 'avatar--you' : ''}`}
                style={{ left: `${avatar.x}%`, top: `${avatar.y}%` }}
                aria-label={`${avatar.displayName}${avatar.clientId === guest.clientId ? ', you' : ''}`}
                onClick={(event) => event.stopPropagation()}
              >
                <span className="avatar-face" style={{ backgroundColor: avatar.color }}>
                  {avatar.displayName.slice(0, 1).toUpperCase()}
                </span>
                <span className="avatar-name">{avatar.displayName}</span>
              </button>
            ))}
            <div className="map-hint">
              <span aria-hidden="true">↗</span>
              Click anywhere to move
            </div>
          </div>
          <p className="map-footnote">Everyone in the room sees your position update in real time.</p>
        </div>

        <aside className="people-card">
          <div className="people-card-heading">
            <div>
              <p className="map-kicker">IN THE ROOM</p>
              <h2>Guests</h2>
            </div>
            <span className="guest-count">{avatars.length}</span>
          </div>
          {avatars.length === 0 ? (
            <p className="empty-guests">Connecting to the lounge…</p>
          ) : (
            <ul className="guest-list">
              {avatars.map((avatar) => (
                <li key={avatar.id} className="guest-row">
                  <span className="guest-avatar" style={{ backgroundColor: avatar.color }}>
                    {avatar.displayName.slice(0, 1).toUpperCase()}
                  </span>
                  <span className="guest-name">{avatar.displayName}</span>
                  {avatar.clientId === guest.clientId && <span className="you-tag">YOU</span>}
                </li>
              ))}
            </ul>
          )}
          <div className="guest-note">
            <span className="guest-note-icon" aria-hidden="true">✦</span>
            <p>Your avatar stays while you’re connected, and leaves when you go.</p>
          </div>
        </aside>
      </section>
      {error && <p className="error-message" role="alert">{error}</p>}
      <footer className="page-footer">A calm corner of the internet <span aria-hidden="true">✳</span></footer>
    </main>
  )
}

export default App
