import { Client, type StompSubscription } from '@stomp/stompjs'
import { useEffect, useRef, useState, type FormEvent, type MouseEvent } from 'react'
import { BrowserRouter, Link, Route, Routes, useNavigate, useParams } from 'react-router-dom'
import { AuthPage, NotFoundPage, ProfilePage } from './AccountPages'
import { apiGet, apiMutate, type PublicProfile } from './api'
import './App.css'

const WS_URL = import.meta.env.VITE_WS_URL
  || `${window.location.protocol === 'https:' ? 'wss:' : 'ws:'}//${window.location.host}/ws`
const AVATAR_COLORS = ['#d87c54', '#538d78', '#6278b9', '#b26b9c', '#c29743', '#4d91a3']

type TopicTable = {
  id: string
  name: string
  description: string
  x: number
  y: number
}

type ThemedRoom = {
  id: string
  name: string
  description: string
  tables: TopicTable[]
}

type Avatar = {
  id: string
  clientId: string
  displayName: string
  color: string
  x: number
  y: number
  seatedTableId: string | null
  profileUsername: string | null
}

type Guest = Omit<Avatar, 'id' | 'seatedTableId' | 'profileUsername'>

type TableChatMessage = {
  id: string
  clientId: string
  displayName: string
  profileUsername: string | null
  content: string
  sentAt: string
}

type TableChatState = {
  tableKey: string | null
  messages: TableChatMessage[]
}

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

type HomePageProps = {
  rooms: ThemedRoom[]
  catalogLoading?: boolean
  activeRoom?: ThemedRoom | null
  activeTable?: TopicTable | null
}

function mergeMessages(
  current: TableChatMessage[],
  incoming: TableChatMessage[],
): TableChatMessage[] {
  const messagesById = new Map(current.map((message) => [message.id, message]))
  incoming.forEach((message) => messagesById.set(message.id, message))
  return [...messagesById.values()].sort((first, second) =>
    Date.parse(first.sentAt) - Date.parse(second.sentAt) || first.id.localeCompare(second.id),
  )
}

function HomePage({
  rooms,
  catalogLoading = false,
  activeRoom = null,
  activeTable = null,
}: HomePageProps) {
  const navigate = useNavigate()
  const [guest] = useState(createGuest)
  const [currentUser, setCurrentUser] = useState<PublicProfile | null>(null)
  const [avatars, setAvatars] = useState<Avatar[]>([])
  const [chatState, setChatState] = useState<TableChatState>({ tableKey: null, messages: [] })
  const [messageDraft, setMessageDraft] = useState('')
  const [connection, setConnection] = useState<'connecting' | 'connected' | 'reconnecting' | 'error'>('connecting')
  const [error, setError] = useState('')
  const clientRef = useRef<Client | null>(null)
  const roomSubscriptionRef = useRef<StompSubscription | null>(null)
  const chatSubscriptionRef = useRef<StompSubscription | null>(null)
  const seatRequestRef = useRef<string | null>(null)

  const selectedRoom = activeRoom
  const selectedTable = activeTable
  const tableChatKey = selectedRoom && selectedTable
    ? `${selectedRoom.id}/${selectedTable.id}`
    : null
  const messages = chatState.tableKey === tableChatKey ? chatState.messages : []
  const currentAvatar = avatars.find((avatar) =>
    avatar.clientId === guest.clientId || avatar.profileUsername === currentUser?.username,
  )
  const isSeatedAtSelectedTable = Boolean(
    selectedTable && currentAvatar?.seatedTableId === selectedTable.id,
  )

  useEffect(() => {
    const controller = new AbortController()

    apiGet<PublicProfile>('/auth/me', { signal: controller.signal })
      .then(setCurrentUser)
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) {
          setError(cause instanceof Error ? cause.message : 'Could not load your account.')
        }
      })

    return () => controller.abort()
  }, [])

  useEffect(() => {
    const client = new Client({
      brokerURL: WS_URL,
      reconnectDelay: 5000,
      onConnect: () => {
        setConnection('connected')
        setError('')
      },
      onWebSocketClose: () => {
        roomSubscriptionRef.current = null
        chatSubscriptionRef.current = null
        seatRequestRef.current = null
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
      roomSubscriptionRef.current = null
      chatSubscriptionRef.current = null
      clientRef.current = null
      void client.deactivate()
    }
  }, [])

  useEffect(() => {
    roomSubscriptionRef.current?.unsubscribe()
    roomSubscriptionRef.current = null

    if (!selectedRoom || connection !== 'connected') {
      return
    }

    const client = clientRef.current
    if (!client?.connected) {
      return
    }

    roomSubscriptionRef.current = client.subscribe(`/topic/rooms/${selectedRoom.id}`, (message) => {
      try {
        setAvatars(JSON.parse(message.body) as Avatar[])
      } catch {
        setError('The room server sent an unreadable update.')
      }
    })

    client.publish({
      destination: `/app/rooms/${selectedRoom.id}/move`,
      body: JSON.stringify(guest),
    })

    return () => {
      roomSubscriptionRef.current?.unsubscribe()
      roomSubscriptionRef.current = null
    }
  }, [connection, guest, selectedRoom])

  useEffect(() => {
    if (!selectedRoom || !selectedTable || connection !== 'connected') {
      seatRequestRef.current = null
      return
    }

    const client = clientRef.current
    if (!client?.connected) {
      return
    }

    if (!currentAvatar || currentAvatar.seatedTableId === selectedTable.id) {
      seatRequestRef.current = null
      return
    }

    const seatRequest = `${currentAvatar.id}/${selectedTable.id}`
    if (seatRequestRef.current === seatRequest) return

    seatRequestRef.current = seatRequest
    client.publish({
      destination: `/app/rooms/${selectedRoom.id}/tables/${selectedTable.id}/sit`,
      body: '{}',
    })
  }, [connection, currentAvatar, selectedRoom, selectedTable])

  useEffect(() => {
    chatSubscriptionRef.current?.unsubscribe()
    chatSubscriptionRef.current = null

    if (!selectedRoom || !selectedTable || connection !== 'connected') {
      return
    }

    const client = clientRef.current
    if (!client?.connected) {
      return
    }

    const controller = new AbortController()
    const chatKey = `${selectedRoom.id}/${selectedTable.id}`

    apiGet<TableChatMessage[]>(
      `/rooms/${encodeURIComponent(selectedRoom.id)}/tables/${encodeURIComponent(selectedTable.id)}/messages`,
      { signal: controller.signal },
    )
      .then((history) => {
        if (history) {
          setChatState((current) => ({
            tableKey: chatKey,
            messages: mergeMessages(current.tableKey === chatKey ? current.messages : [], history),
          }))
        }
      })
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) {
          setError(cause instanceof Error ? cause.message : 'Could not load table chat history.')
        }
      })

    chatSubscriptionRef.current = client.subscribe(
      `/topic/rooms/${selectedRoom.id}/tables/${selectedTable.id}/messages`,
      (message) => {
        try {
          const incoming = JSON.parse(message.body) as TableChatMessage
          setChatState((current) => ({
            tableKey: chatKey,
            messages: mergeMessages(current.tableKey === chatKey ? current.messages : [], [incoming]),
          }))
        } catch {
          setError('The table chat sent an unreadable message.')
        }
      },
    )

    return () => {
      controller.abort()
      chatSubscriptionRef.current?.unsubscribe()
      chatSubscriptionRef.current = null
    }
  }, [connection, selectedRoom, selectedTable])

  function moveAvatar(event: MouseEvent<HTMLDivElement>) {
    const client = clientRef.current
    if (!client?.connected || !selectedRoom) {
      setError('The room connection is not ready yet.')
      return
    }

    const bounds = event.currentTarget.getBoundingClientRect()
    const x = Math.max(0, Math.min(100, ((event.clientX - bounds.left) / bounds.width) * 100))
    const y = Math.max(0, Math.min(100, ((event.clientY - bounds.top) / bounds.height) * 100))

    setError('')
    client.publish({
      destination: `/app/rooms/${selectedRoom.id}/move`,
      body: JSON.stringify({
        ...guest,
        x: Math.round(x * 10) / 10,
        y: Math.round(y * 10) / 10,
      }),
    })
  }

  function sitAtTable(table: TopicTable) {
    const client = clientRef.current
    if (!client?.connected || !selectedRoom) {
      setError('The room connection is not ready yet.')
      return
    }

    setError('')
    navigate(`/${selectedRoom.id}/${table.id}`)
  }

  function leaveRoom() {
    if (clientRef.current?.connected && selectedRoom) {
      clientRef.current.publish({
        destination: `/app/rooms/${selectedRoom.id}/leave`,
        body: '{}',
      })
    }
    setAvatars([])
    navigate('/')
  }

  async function logOut() {
    try {
      await apiMutate<void>('/auth/logout', 'POST')
      setCurrentUser(null)
      navigate('/')
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Could not log out.')
    }
  }

  function enterRoom(roomId: string) {
    setAvatars([])
    navigate(`/${roomId}`)
  }

  function sendMessage(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const client = clientRef.current
    if (!client?.connected || !selectedRoom || !selectedTable || !isSeatedAtSelectedTable
        || !messageDraft.trim()) {
      return
    }

    client.publish({
      destination: `/app/rooms/${selectedRoom.id}/tables/${selectedTable.id}/messages`,
      body: JSON.stringify({ content: messageDraft }),
    })
    setMessageDraft('')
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
        <Link className="brand" to="/" aria-label="Orbbit home" onClick={leaveRoom}>
          <span className="brand-mark" aria-hidden="true">o</span>
          <span>orbbit</span>
        </Link>
        <div className="topbar-actions">
          <div className={`connection connection--${connection}`} role="status">
            <span className="connection-dot" />
            {connectionLabel}
          </div>
          {currentUser ? (
            <nav className="account-nav" aria-label="Account">
              <Link to={`/${currentUser.username}`}>{currentUser.displayName}</Link>
              <button type="button" onClick={logOut}>Log out</button>
            </nav>
          ) : (
            <nav className="account-nav" aria-label="Account">
              <Link to="/login">Log in</Link>
              <Link className="account-nav-primary" to="/register">Sign up</Link>
            </nav>
          )}
        </div>
      </header>

      {!selectedRoom ? (
        <section className="room-feed">
          <p className="eyebrow">YOUR SHARED SPACE</p>
          <h1>Find your focus.</h1>
          <p className="welcome-copy">Choose a room and find a table to join.</p>

          {catalogLoading || (rooms.length === 0 && !error) ? (
            <p className="empty-rooms">Loading rooms…</p>
          ) : (
            <div className="room-grid">
              {rooms.map((room, index) => (
                <button
                  type="button"
                  className="room-card"
                  key={room.id}
                  onClick={() => enterRoom(room.id)}
                >
                  <span className={`room-card-icon room-card-icon--${index % 3}`} aria-hidden="true">
                    {['✳', '☕', '✦'][index % 3]}
                  </span>
                  <span className="room-card-title">{room.name}</span>
                  <span className="room-card-description">{room.description}</span>
                  <span className="room-card-meta">{room.tables.length} topic tables</span>
                </button>
              ))}
            </div>
          )}
        </section>
      ) : selectedTable ? (
        <section className="table-view">
          <button
            type="button"
            className="back-link"
            onClick={() => navigate(`/${selectedRoom.id}`)}
          >
            ← Back to {selectedRoom.name}
          </button>
          <div className="table-view-heading">
            <div>
              <p className="map-kicker">{selectedRoom.name}</p>
              <h1>{selectedTable.name}</h1>
              <p className="welcome-copy">{selectedTable.description}</p>
            </div>
            <span className="live-pill"><span /> Live table chat</span>
          </div>
          <div className="table-view-layout">
            <main className="table-main-content">
              <section className="shared-screen" aria-label="Main table screen">
                <div className="shared-screen-stage">
                  <span className="shared-screen-icon" aria-hidden="true">✦</span>
                  <strong>Shared table screen</strong>
                  <span>Images, notes, and shared content will appear here.</span>
                </div>
                <div className="shared-screen-details">
                  <p className="map-kicker">{selectedRoom.name}</p>
                  <h2>{selectedTable.name}</h2>
                  <p>{selectedTable.description}</p>
                </div>
              </section>
            </main>
            <aside className="table-chat">
              <div className="table-chat-heading">
                <div>
                  <p className="map-kicker">TABLE CHAT</p>
                  <h2>Conversation</h2>
                </div>
                <span className="live-pill"><span /> Live</span>
              </div>
              <div className="chat-panel">
                <div className="chat-messages" aria-live="polite">
                  {messages.length === 0 ? (
                    <p className="empty-chat">You’re at the table. Say hello and start the conversation.</p>
                  ) : (
                    messages.map((message) => (
                      <article
                        className={`chat-message ${
                          message.clientId === guest.clientId
                            || message.profileUsername === currentUser?.username
                            ? 'chat-message--you'
                            : ''
                        }`}
                        key={message.id}
                      >
                        <div className="chat-message-meta">
                          {message.profileUsername ? (
                            <Link to={`/${message.profileUsername}`}>{message.displayName}</Link>
                          ) : (
                            <strong>{message.displayName}</strong>
                          )}
                          <time dateTime={message.sentAt}>
                            {new Date(message.sentAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}
                          </time>
                        </div>
                        <p>{message.content}</p>
                      </article>
                    ))
                  )}
                </div>
                <form className="chat-composer" onSubmit={sendMessage}>
                  <label className="visually-hidden" htmlFor="table-message">Message</label>
                  <input
                    id="table-message"
                    maxLength={500}
                    value={messageDraft}
                    onChange={(event) => setMessageDraft(event.target.value)}
                    placeholder="Write a message…"
                    autoComplete="off"
                  />
                  <button
                    type="submit"
                    disabled={!messageDraft.trim() || connection !== 'connected' || !isSeatedAtSelectedTable}
                  >
                    Send
                  </button>
                </form>
              </div>
              <p className="chat-note">The latest 100 saved messages are shown.</p>
            </aside>
          </div>
        </section>
      ) : (
        <section className="room-page">
          <button type="button" className="back-link" onClick={leaveRoom}>← All rooms</button>
          <section className="welcome room-welcome">
            <div>
              <p className="eyebrow">ROOM MAP</p>
              <h1>{selectedRoom.name}</h1>
              <p className="welcome-copy">{selectedRoom.description}</p>
            </div>
            <span className="room-pill">
              <span className="room-pill-icon" aria-hidden="true">◉</span>
              {avatars.length} {avatars.length === 1 ? 'guest' : 'guests'}
            </span>
          </section>

          <section className="room-layout" aria-label={`${selectedRoom.name} room`}>
            <div className="map-card">
              <div className="room-map" onClick={moveAvatar} aria-label="Room map. Click to move your avatar.">
                <div className="map-window" aria-hidden="true"><span /><span /><span /></div>
                <div className="map-plant map-plant--left" aria-hidden="true">✳</div>
                <div className="map-plant map-plant--right" aria-hidden="true">✿</div>
                <div className="map-rug" aria-hidden="true" />
                <div className="map-center-label" aria-hidden="true">
                  <span>✦</span>
                  <span>make yourself at home</span>
                </div>
                {selectedRoom.tables.map((table) => (
                  <button
                    type="button"
                    key={table.id}
                    className="topic-table"
                    style={{ left: `${table.x}%`, top: `${table.y}%` }}
                    onClick={(event) => {
                      event.stopPropagation()
                      sitAtTable(table)
                    }}
                    aria-label={`Sit at ${table.name}`}
                    title={table.description}
                  >
                    <span className="topic-table-mark" aria-hidden="true">✦</span>
                    <span className="topic-table-name">{table.name}</span>
                  </button>
                ))}
                {avatars.map((avatar) => (
                  (() => {
                    const isYou = avatar.clientId === guest.clientId
                      || avatar.profileUsername === currentUser?.username
                    const avatarContent = (
                      <>
                        <span className="avatar-face" style={{ backgroundColor: avatar.color }}>
                          {avatar.displayName.slice(0, 1).toUpperCase()}
                        </span>
                        <span className="avatar-name">{avatar.displayName}</span>
                      </>
                    )

                    return avatar.profileUsername ? (
                      <button
                        type="button"
                        key={avatar.id}
                        className={`avatar avatar--profile ${isYou ? 'avatar--you' : ''} ${avatar.seatedTableId ? 'avatar--seated' : ''}`}
                        style={{ left: `${avatar.x}%`, top: `${avatar.y}%` }}
                        aria-label={`View ${avatar.displayName}'s profile${isYou ? ', you' : ''}`}
                        onClick={(event) => {
                          event.stopPropagation()
                          navigate(`/${avatar.profileUsername}`)
                        }}
                      >
                        {avatarContent}
                      </button>
                    ) : (
                  <button
                    type="button"
                    key={avatar.id}
                    className={`avatar ${isYou ? 'avatar--you' : ''} ${avatar.seatedTableId ? 'avatar--seated' : ''}`}
                    style={{ left: `${avatar.x}%`, top: `${avatar.y}%` }}
                    aria-label={`${avatar.displayName}${isYou ? ', you' : ''}`}
                    onClick={(event) => event.stopPropagation()}
                  >
                    {avatarContent}
                  </button>
                    )
                  })()
                ))}
                <div className="map-hint">
                  <span aria-hidden="true">↗</span>
                  Click the floor to move or a table to join
                </div>
              </div>
              <p className="map-footnote">The room updates live for everyone here.</p>
            </div>

            <aside className="people-card table-list">
              <div className="people-card-heading">
                <div>
                  <p className="map-kicker">TOPICS</p>
                  <h2>Tables</h2>
                </div>
                <span className="guest-count">{selectedRoom.tables.length}</span>
              </div>
              <ul className="topic-list">
                {selectedRoom.tables.map((table) => (
                  <li key={table.id}>
                    <button type="button" className="topic-list-item" onClick={() => sitAtTable(table)}>
                      <strong>{table.name}</strong>
                      <span>{table.description}</span>
                      <span className="topic-list-action">Join table →</span>
                    </button>
                  </li>
                ))}
              </ul>
            </aside>
          </section>
        </section>
      )}

      {error && <p className="error-message" role="alert">{error}</p>}
      <footer className="page-footer">A calm corner of the internet <span aria-hidden="true">✳</span></footer>
    </main>
  )
}

type RoomRouteProps = {
  rooms: ThemedRoom[]
  catalogLoading: boolean
  catalogError: string
}

function RoomRoute({ rooms, catalogLoading, catalogError }: RoomRouteProps) {
  const { roomName = '', tableName } = useParams()

  if (catalogError) return <CatalogErrorPage message={catalogError} />
  if (catalogLoading) {
    return (
      <main className="app-shell account-page">
        <p className="empty-rooms">Loading rooms…</p>
      </main>
    )
  }

  const room = rooms.find((item) => item.id === roomName)
  if (!room) {
    return tableName ? <NotFoundPage /> : <ProfilePage username={roomName} />
  }

  const table = tableName ? room.tables.find((item) => item.id === tableName) : null
  if (tableName && !table) return <NotFoundPage />

  return <HomePage rooms={rooms} activeRoom={room} activeTable={table} />
}

function CatalogErrorPage({ message }: { message: string }) {
  return (
    <main className="app-shell account-page">
      <p className="error-message" role="alert">{message}</p>
      <Link to="/">Back to Orbbit</Link>
    </main>
  )
}

function AppRoutes() {
  const [rooms, setRooms] = useState<ThemedRoom[]>([])
  const [catalogLoading, setCatalogLoading] = useState(true)
  const [catalogError, setCatalogError] = useState('')

  useEffect(() => {
    const controller = new AbortController()
    apiGet<ThemedRoom[]>('/rooms', { signal: controller.signal })
      .then((catalog) => setRooms(catalog ?? []))
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) {
          setCatalogError(cause instanceof Error ? cause.message : 'Could not load the room catalog.')
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) setCatalogLoading(false)
      })
    return () => controller.abort()
  }, [])

  return (
    <Routes>
      <Route
        path="/"
        element={catalogError
          ? <CatalogErrorPage message={catalogError} />
          : <HomePage rooms={rooms} catalogLoading={catalogLoading} />}
      />
      <Route path="/login" element={<AuthPage mode="login" />} />
      <Route path="/register" element={<AuthPage mode="register" />} />
      <Route
        path="/:roomName/:tableName?"
        element={
          <RoomRoute
            rooms={rooms}
            catalogLoading={catalogLoading}
            catalogError={catalogError}
          />
        }
      />
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  )
}

function App() {
  return (
    <BrowserRouter>
      <AppRoutes />
    </BrowserRouter>
  )
}

export default App
