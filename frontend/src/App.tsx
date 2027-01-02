import { Client, type StompSubscription } from '@stomp/stompjs'
import { useEffect, useRef, useState, type FormEvent, type MouseEvent } from 'react'
import { BrowserRouter, Link, Route, Routes, useNavigate, useParams } from 'react-router-dom'
import { AuthPage, NotFoundPage, ProfilePage } from './AccountPages'
import { apiGet, apiMutate, type PublicProfile } from './api'
import { FriendsPage, PrivateChatPage } from './SocialPages'
import { TableMedia } from './TableMedia'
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

type CallParticipant = {
  participantId: string
  displayName: string
  color: string
}

type CallRosterEvent = {
  kind: 'state'
  participants?: CallParticipant[]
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
  const [callRosters, setCallRosters] = useState<Record<string, CallParticipant[]>>({})
  const [chatState, setChatState] = useState<TableChatState>({ tableKey: null, messages: [] })
  const [messageDraft, setMessageDraft] = useState('')
  const [pendingTable, setPendingTable] = useState<TopicTable | null>(null)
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
  const roomPresenceReady = Boolean(currentAvatar)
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
        setCallRosters({})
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
    if (!selectedRoom || !roomPresenceReady || connection !== 'connected') return

    const client = clientRef.current
    if (!client?.connected) return

    const subscriptions: StompSubscription[] = []
    selectedRoom.tables.forEach((table) => {
      const tableKey = `${selectedRoom.id}/${table.id}`
      const destination = `/topic/rooms/${selectedRoom.id}/tables/${table.id}/calls`
      const requestId = crypto.randomUUID()
      let receivedLiveUpdate = false
      const applyCallState = (body: string) => {
        const event = JSON.parse(body) as CallRosterEvent
        setCallRosters((current) => ({
          ...current,
          [tableKey]: event.participants ?? [],
        }))
      }

      subscriptions.push(client.subscribe(destination, (message) => {
        try {
          receivedLiveUpdate = true
          applyCallState(message.body)
        } catch {
          setError('A table sent an unreadable call roster.')
        }
      }))
      subscriptions.push(client.subscribe(`${destination}/state/${requestId}`, (message) => {
        try {
          if (!receivedLiveUpdate) applyCallState(message.body)
        } catch {
          setError('A table sent an unreadable call snapshot.')
        }
      }))
      client.publish({
        destination: `/app/rooms/${selectedRoom.id}/tables/${table.id}/calls/state`,
        body: JSON.stringify({ requestId }),
      })
    })

    return () => subscriptions.forEach((subscription) => subscription.unsubscribe())
  }, [connection, roomPresenceReady, selectedRoom])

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

  function enterTable(table: TopicTable) {
    const client = clientRef.current
    if (!client?.connected || !selectedRoom) {
      setError('The room connection is not ready yet.')
      return
    }

    setError('')
    navigate(`/${selectedRoom.id}/${table.id}`)
  }

  function confirmTableEntry() {
    if (!pendingTable) return
    const table = pendingTable
    setPendingTable(null)
    enterTable(table)
  }

  useEffect(() => {
    if (!pendingTable) return
    function closeOnEscape(event: KeyboardEvent) {
      if (event.key === 'Escape') setPendingTable(null)
    }
    window.addEventListener('keydown', closeOnEscape)
    return () => window.removeEventListener('keydown', closeOnEscape)
  }, [pendingTable])

  function leaveRoom() {
    if (clientRef.current?.connected && selectedRoom) {
      clientRef.current.publish({
        destination: `/app/rooms/${selectedRoom.id}/leave`,
        body: '{}',
      })
    }
    setAvatars([])
    setCallRosters({})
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
    setCallRosters({})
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
              <Link to="/friends">Friends</Link>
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
              <TableMedia
                key={`${selectedRoom.id}/${selectedTable.id}`}
                roomId={selectedRoom.id}
                tableId={selectedTable.id}
                isSeated={isSeatedAtSelectedTable}
                canShareMedia={Boolean(currentUser) && isSeatedAtSelectedTable}
                participantName={currentAvatar?.displayName ?? currentUser?.displayName ?? guest.displayName}
                participantColor={currentAvatar?.color ?? currentUser?.avatarColor ?? guest.color}
                clientRef={clientRef}
                connection={connection}
              />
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
                  (() => {
                    const roster = callRosters[`${selectedRoom.id}/${table.id}`] ?? []
                    return (
                  <button
                    type="button"
                    key={table.id}
                    className="topic-table"
                    style={{ left: `${table.x}%`, top: `${table.y}%` }}
                    onClick={(event) => {
                      event.stopPropagation()
                      setPendingTable(table)
                    }}
                    aria-label={`Preview ${table.name}${roster.length > 0 ? `, ${roster.length} students in call` : ''}`}
                    title={table.description}
                  >
                    <span className="topic-table-mark" aria-hidden="true">✦</span>
                    <span className="topic-table-name">{table.name}</span>
                    {roster.length > 0 && (
                      <span className="topic-table-callers" aria-hidden="true">
                        {roster.slice(0, 3).map((participant) => (
                          <span
                            className="topic-table-caller"
                            key={participant.participantId}
                            style={{ backgroundColor: participant.color }}
                            title={participant.displayName}
                          >
                            {participant.displayName.slice(0, 1).toUpperCase()}
                          </span>
                        ))}
                        {roster.length > 3 && <span className="topic-table-caller-overflow">+{roster.length - 3}</span>}
                      </span>
                    )}
                  </button>
                    )
                  })()
                ))}
                {avatars.filter((avatar) => !avatar.seatedTableId).map((avatar) => (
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
                        className={`avatar avatar--profile ${isYou ? 'avatar--you' : ''}`}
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
                    className={`avatar ${isYou ? 'avatar--you' : ''}`}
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
                  Click the floor to move or a table to preview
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
                    <button type="button" className="topic-list-item" onClick={() => setPendingTable(table)}>
                      <strong>{table.name}</strong>
                      {(callRosters[`${selectedRoom.id}/${table.id}`] ?? []).length > 0 && (
                        <span className="topic-list-call-roster" aria-label="Students currently in the call">
                          {(callRosters[`${selectedRoom.id}/${table.id}`] ?? []).slice(0, 5).map((participant) => (
                            <span
                              className="topic-list-call-avatar"
                              key={participant.participantId}
                              style={{ backgroundColor: participant.color }}
                              title={participant.displayName}
                              aria-label={participant.displayName}
                              role="img"
                            >
                              {participant.displayName.slice(0, 1).toUpperCase()}
                            </span>
                          ))}
                          {(callRosters[`${selectedRoom.id}/${table.id}`] ?? []).length > 5 && (
                            <span className="topic-list-call-overflow">
                              +{(callRosters[`${selectedRoom.id}/${table.id}`] ?? []).length - 5}
                            </span>
                          )}
                          <span className="topic-list-call-count">
                            {(callRosters[`${selectedRoom.id}/${table.id}`] ?? []).length} in call
                          </span>
                        </span>
                      )}
                      <span>{table.description}</span>
                      <span className="topic-list-action">Preview table →</span>
                    </button>
                  </li>
                ))}
              </ul>
            </aside>
          </section>
        </section>
      )}

      {pendingTable && selectedRoom && (
        <div
          className="table-confirm-backdrop"
          onClick={() => setPendingTable(null)}
        >
          <section
            className="table-confirm-dialog"
            role="dialog"
            aria-modal="true"
            aria-labelledby="table-confirm-title"
            onClick={(event) => event.stopPropagation()}
          >
            <p className="map-kicker">JOIN TABLE</p>
            <h2 id="table-confirm-title">{pendingTable.name}</h2>
            <p className="table-confirm-description">{pendingTable.description}</p>
            <p className="table-confirm-voice-note">
              You’ll automatically join this table’s voice call. Your microphone and camera will stay off.
            </p>
            {(callRosters[`${selectedRoom.id}/${pendingTable.id}`] ?? []).length > 0 && (
              <div className="table-confirm-callers">
                <strong>In the call</strong>
                <div className="topic-list-call-roster">
                  {(callRosters[`${selectedRoom.id}/${pendingTable.id}`] ?? []).map((participant) => (
                    <span
                      className="topic-list-call-avatar"
                      key={participant.participantId}
                      style={{ backgroundColor: participant.color }}
                      title={participant.displayName}
                      aria-label={participant.displayName}
                      role="img"
                    >
                      {participant.displayName.slice(0, 1).toUpperCase()}
                    </span>
                  ))}
                </div>
              </div>
            )}
            <div className="table-confirm-actions">
              <button type="button" className="secondary-button" onClick={() => setPendingTable(null)}>
                Cancel
              </button>
              <button type="button" onClick={confirmTableEntry} autoFocus>
                Enter table
              </button>
            </div>
          </section>
        </div>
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
      <Route path="/friends" element={<FriendsPage />} />
      <Route path="/messages/:username" element={<PrivateChatPage />} />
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
