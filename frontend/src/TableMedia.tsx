import { Client, type StompSubscription } from '@stomp/stompjs'
import { useCallback, useEffect, useRef, useState, type FormEvent, type MouseEvent, type RefObject } from 'react'
import { apiGet, apiMutate, apiUpload, type TableMediaSnapshot, type TableImage } from './api'

type TableMediaProps = {
  roomId: string
  tableId: string
  isSeated: boolean
  canShareMedia: boolean
  participantName: string
  participantColor: string
  clientRef: RefObject<Client | null>
  connection: 'connecting' | 'connected' | 'reconnecting' | 'error'
}

type Point = { x: number; y: number }
type MediaSlot = 'microphone' | 'camera' | 'screen'
type TableTab = 'call' | 'board'
type CallParticipant = {
  participantId: string
  displayName: string
  color: string
}

const EMPTY_MEDIA: TableMediaSnapshot = { images: [] }

export function TableMedia({
  roomId,
  tableId,
  isSeated,
  canShareMedia,
  participantName,
  participantColor,
  clientRef,
  connection,
}: TableMediaProps) {
  const [mediaState, setMediaState] = useState<{ key: string; snapshot: TableMediaSnapshot }>({
    key: '',
    snapshot: EMPTY_MEDIA,
  })
  const [selectedImageId, setSelectedImageId] = useState('')
  const [addCalloutMode, setAddCalloutMode] = useState(false)
  const [calloutPoint, setCalloutPoint] = useState<Point | null>(null)
  const [selectedCalloutId, setSelectedCalloutId] = useState('')
  const [label, setLabel] = useState('')
  const [description, setDescription] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [activeTab, setActiveTab] = useState<TableTab>('call')
  const mediaSubscriptionRef = useRef<StompSubscription | null>(null)
  const tableKey = `${roomId}/${tableId}`
  const media = mediaState.key === tableKey ? mediaState.snapshot : EMPTY_MEDIA

  const applySnapshot = useCallback((snapshot: TableMediaSnapshot) => {
    setMediaState({ key: tableKey, snapshot })
  }, [tableKey])

  useEffect(() => {
    const controller = new AbortController()
    const path = `/rooms/${encodeURIComponent(roomId)}/tables/${encodeURIComponent(tableId)}/images`
    const client = clientRef.current
    let receivedRealtimeUpdate = false

    mediaSubscriptionRef.current?.unsubscribe()
    mediaSubscriptionRef.current = null
    if (client?.connected && connection === 'connected') {
      mediaSubscriptionRef.current = client.subscribe(
        `/topic/rooms/${roomId}/tables/${tableId}/media`,
        (frame) => {
          try {
            receivedRealtimeUpdate = true
            applySnapshot(JSON.parse(frame.body) as TableMediaSnapshot)
          } catch {
            setError('The table sent an unreadable media update.')
          }
        },
      )
    }

    apiGet<TableMediaSnapshot>(path, { signal: controller.signal })
      .then((snapshot) => {
        if (snapshot && !receivedRealtimeUpdate) applySnapshot(snapshot)
      })
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) {
          setError(cause instanceof Error ? cause.message : 'Could not load shared images.')
        }
      })

    return () => {
      controller.abort()
      mediaSubscriptionRef.current?.unsubscribe()
      mediaSubscriptionRef.current = null
    }
  }, [applySnapshot, clientRef, connection, roomId, tableId])

  const selectedImage = media.images.find((image) => image.id === selectedImageId)
    ?? media.images[0]
  const selectedCallout = selectedImage?.callouts.find((callout) => callout.id === selectedCalloutId)

  async function uploadImage(event: FormEvent<HTMLInputElement>) {
    const file = event.currentTarget.files?.[0]
    event.currentTarget.value = ''
    if (!file) return
    setBusy(true)
    setError('')
    try {
      const formData = new FormData()
      formData.append('image', file)
      const updated = await apiUpload<TableMediaSnapshot>(
        `/rooms/${encodeURIComponent(roomId)}/tables/${encodeURIComponent(tableId)}/images`,
        formData,
      )
      if (updated) {
        applySnapshot(updated)
        const latestImage = updated.images[updated.images.length - 1]
        if (latestImage) setSelectedImageId(latestImage.id)
      }
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Could not share this image.')
    } finally {
      setBusy(false)
    }
  }

  function chooseCalloutPosition(event: MouseEvent<HTMLDivElement>) {
    if (!addCalloutMode) return
    const bounds = event.currentTarget.getBoundingClientRect()
    setCalloutPoint({
      x: Math.round(Math.max(0, Math.min(100, ((event.clientX - bounds.left) / bounds.width) * 100)) * 10) / 10,
      y: Math.round(Math.max(0, Math.min(100, ((event.clientY - bounds.top) / bounds.height) * 100)) * 10) / 10,
    })
    setSelectedCalloutId('')
  }

  async function saveCallout(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!selectedImage || !calloutPoint) return
    setBusy(true)
    setError('')
    try {
      const updated = await apiMutate<TableMediaSnapshot>(
        `/rooms/${encodeURIComponent(roomId)}/tables/${encodeURIComponent(tableId)}/images/${selectedImage.id}/callouts`,
        'POST',
        { label, description, ...calloutPoint },
      )
      if (updated) {
        applySnapshot(updated)
        setSelectedImageId(selectedImage.id)
      }
      setLabel('')
      setDescription('')
      setCalloutPoint(null)
      setAddCalloutMode(false)
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Could not save this topic callout.')
    } finally {
      setBusy(false)
    }
  }

  async function removeCallout(image: TableImage, calloutId: string) {
    setBusy(true)
    setError('')
    try {
      const updated = await apiMutate<TableMediaSnapshot>(
        `/rooms/${encodeURIComponent(roomId)}/tables/${encodeURIComponent(tableId)}/images/${image.id}/callouts/${calloutId}`,
        'DELETE',
      )
      if (updated) applySnapshot(updated)
      setSelectedCalloutId('')
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Could not remove this topic callout.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="table-media-stack">
      <nav className="table-media-tabs" aria-label="Table view">
        <button
          type="button"
          className={activeTab === 'call' ? 'table-media-tab table-media-tab--active' : 'table-media-tab'}
          aria-pressed={activeTab === 'call'}
          onClick={() => setActiveTab('call')}
        >
          Call
        </button>
        <button
          type="button"
          className={activeTab === 'board' ? 'table-media-tab table-media-tab--active' : 'table-media-tab'}
          aria-pressed={activeTab === 'board'}
          onClick={() => setActiveTab('board')}
        >
          Board
        </button>
      </nav>
      <div className="table-media-tab-panel" hidden={activeTab !== 'call'}>
        <TableCall
          roomId={roomId}
          tableId={tableId}
          isSeated={isSeated}
          participantName={participantName}
          participantColor={participantColor}
          clientRef={clientRef}
          connection={connection}
        />
      </div>
      <div className="table-media-tab-panel" hidden={activeTab !== 'board'}>
      <section className="shared-screen" aria-label="Shared table board">
        <div className="shared-screen-details">
          <p className="map-kicker">SHARED IMAGES</p>
          <h2>Explore together</h2>
          <p>Share a reference image and add topic pins at percentage-based positions.</p>
        </div>
        <div className="image-toolbar">
          <label className={`image-upload-button ${!canShareMedia || busy ? 'image-upload-button--disabled' : ''}`}>
            Share image
            <input
              type="file"
              accept="image/jpeg,image/png"
              disabled={!canShareMedia || busy}
              onChange={uploadImage}
              aria-label="Share a PNG or JPEG image"
            />
          </label>
          {selectedImage && (
            <button
              type="button"
              className={addCalloutMode ? 'image-tool-button image-tool-button--active' : 'image-tool-button'}
              disabled={!canShareMedia || busy}
              onClick={() => {
                setAddCalloutMode((active) => !active)
                setCalloutPoint(null)
                setSelectedCalloutId('')
              }}
            >
              {addCalloutMode ? 'Cancel pin' : 'Add topic pin'}
            </button>
          )}
        </div>

        {media.images.length === 0 ? (
          <div className="shared-screen-stage">
            <span className="shared-screen-icon" aria-hidden="true">✦</span>
            <strong>No shared images yet</strong>
            <span>
              {canShareMedia
                ? 'Choose a PNG or JPEG to add a visual reference for the table.'
                : isSeated
                  ? 'Sign in to share an image with this table.'
                  : 'Sit at this table to share an image.'}
            </span>
          </div>
        ) : (
          <>
            <div className="shared-image-stage">
              {selectedImage && (
                <div
                  className={`shared-image-frame ${addCalloutMode ? 'shared-image-frame--placing' : ''}`}
                  onClick={chooseCalloutPosition}
                >
                  <img src={selectedImage.imageUrl} alt={selectedImage.fileName} />
                  {selectedImage.callouts.map((callout, index) => (
                    <button
                      type="button"
                      key={callout.id}
                      className={`topic-callout ${selectedCalloutId === callout.id ? 'topic-callout--active' : ''}`}
                      style={{ left: `${callout.x}%`, top: `${callout.y}%` }}
                      aria-label={`Topic ${index + 1}: ${callout.label}`}
                      title={callout.label}
                      onClick={(event) => {
                        event.stopPropagation()
                        setSelectedCalloutId(callout.id)
                        setCalloutPoint(null)
                        setAddCalloutMode(false)
                      }}
                    >
                      {index + 1}
                    </button>
                  ))}
                  {calloutPoint && (
                    <span
                      className="topic-callout topic-callout--draft"
                      style={{ left: `${calloutPoint.x}%`, top: `${calloutPoint.y}%` }}
                    >
                      +
                    </span>
                  )}
                </div>
              )}
            </div>
            <div className="shared-image-list" aria-label="Images shared at this table">
              {media.images.map((image) => (
                <button
                  type="button"
                  className={`shared-image-thumb ${selectedImage?.id === image.id ? 'shared-image-thumb--active' : ''}`}
                  key={image.id}
                  onClick={() => {
                    setSelectedImageId(image.id)
                    setSelectedCalloutId('')
                    setCalloutPoint(null)
                    setAddCalloutMode(false)
                  }}
                  aria-label={`View ${image.fileName}`}
                  title={image.fileName}
                >
                  <img src={image.imageUrl} alt="" />
                </button>
              ))}
            </div>
          </>
        )}

        {addCalloutMode && !calloutPoint && selectedImage && (
          <p className="media-hint">Click on the image to choose where to place the topic pin.</p>
        )}
        {calloutPoint && selectedImage && (
          <form className="callout-form" onSubmit={saveCallout}>
            <label htmlFor="callout-label">Topic label</label>
            <input
              id="callout-label"
              maxLength={80}
              required
              value={label}
              onChange={(event) => setLabel(event.target.value)}
              placeholder="What should people notice?"
            />
            <label htmlFor="callout-description">Details</label>
            <textarea
              id="callout-description"
              maxLength={400}
              rows={3}
              value={description}
              onChange={(event) => setDescription(event.target.value)}
              placeholder="Add a little context (optional)"
            />
            <div className="media-actions">
              <button type="submit" disabled={busy || !label.trim()}>Save topic pin</button>
              <button
                type="button"
                className="secondary-button"
                disabled={busy}
                onClick={() => setCalloutPoint(null)}
              >
                Cancel
              </button>
            </div>
          </form>
        )}
        {selectedCallout && selectedImage && (
          <div className="callout-details">
            <div>
              <strong>{selectedCallout.label}</strong>
              <p>{selectedCallout.description || 'No extra details.'}</p>
            </div>
            {canShareMedia && (
              <button
                type="button"
                className="text-button"
                disabled={busy}
                onClick={() => removeCallout(selectedImage, selectedCallout.id)}
              >
                Remove pin
              </button>
            )}
          </div>
        )}
        <p className="chat-note">PNG and JPEG images up to 5 MB are saved with this table.</p>
        {error && <p className="error-message" role="alert">{error}</p>}
      </section>
      </div>
    </div>
  )
}

type PeerState = {
  connection: RTCPeerConnection
  senders: Record<MediaSlot, RTCRtpSender>
  transceivers: Record<MediaSlot, RTCRtpTransceiver>
  pendingCandidates: RTCIceCandidateInit[]
  localCandidates: RTCIceCandidateInit[]
  receivedCandidateKeys: Set<string>
  offerRetryTimer: number | null
  offerStarted: boolean
  renegotiationRequested: boolean
  lastRemoteOfferSdp: string | null
  answerReady: boolean
  iceCandidateErrorCode: number | null
  iceCandidateErrorServer: 'TURN' | 'STUN' | 'other' | null
}

type PeerAudioDiagnostics = {
  connectionState: RTCPeerConnectionState
  iceConnectionState: RTCIceConnectionState
  iceGatheringState: RTCIceGatheringState
  signalingState: RTCSignalingState
  localDescriptionType: RTCSdpType | null
  remoteDescriptionType: RTCSdpType | null
  localCandidateCount: number
  remoteCandidateCount: number
  iceCandidateErrorCode: number | null
  iceCandidateErrorServer: 'TURN' | 'STUN' | 'other' | null
  audioSenderTrackState: MediaStreamTrackState | 'none'
  audioSenderTrackSource: 'silence' | 'microphone' | 'none'
  audioSenderTrackEnabled: boolean
  audioTransceiverDirection: RTCRtpTransceiverDirection
  audioCurrentDirection: RTCRtpTransceiverDirection | null
  outboundAudioReportCount: number
  inboundAudioReportCount: number
  audioBytesSent: number
  audioBytesReceived: number
  inboundAudioLevel: number | null
  outboundAudioLevel: number | null
}

type CallEvent = {
  kind: 'state' | 'signal'
  participantIds?: string[]
  participants?: CallParticipant[]
  fromParticipantId?: string
  toParticipantId?: string
  descriptionType?: 'offer' | 'answer' | 'renegotiate'
  sdp?: string
  candidate?: string
  sdpMid?: string | null
  sdpMLineIndex?: number | null
}

type TableCallProps = {
  roomId: string
  tableId: string
  isSeated: boolean
  participantName: string
  participantColor: string
  clientRef: RefObject<Client | null>
  connection: 'connecting' | 'connected' | 'reconnecting' | 'error'
}

function TableCall({
  roomId,
  tableId,
  isSeated,
  participantName,
  participantColor,
  clientRef,
  connection,
}: TableCallProps) {
  const [participantId] = useState(() => crypto.randomUUID())
  const joined = isSeated && connection === 'connected'
  const [participants, setParticipants] = useState<CallParticipant[]>([])
  const [participantIds, setParticipantIds] = useState<string[]>([])
  const [microphoneOn, setMicrophoneOn] = useState(false)
  const [cameraOn, setCameraOn] = useState(false)
  const [screenOn, setScreenOn] = useState(false)
  const [microphoneStream, setMicrophoneStream] = useState<MediaStream | null>(null)
  const [cameraStream, setCameraStream] = useState<MediaStream | null>(null)
  const [screenStream, setScreenStream] = useState<MediaStream | null>(null)
  const [speakingParticipantIds, setSpeakingParticipantIds] = useState<Set<string>>(() => new Set())
  const [remoteMedia, setRemoteMedia] = useState<Map<string, {
    stream: MediaStream
    kind: 'audio' | 'video'
    participantId: string
    slot: 'camera' | 'screen'
    active: boolean
  }>>(new Map())
  const [peerAudioDiagnostics, setPeerAudioDiagnostics] = useState<Map<string, PeerAudioDiagnostics>>(new Map())
  const [diagnosticsError, setDiagnosticsError] = useState('')
  const [error, setError] = useState('')
  const participantsSubscriptionRef = useRef<StompSubscription | null>(null)
  const signalSubscriptionRef = useRef<StompSubscription | null>(null)
  const peerConnectionsRef = useRef(new Map<string, PeerState>())
  const renegotiateRef = useRef<(() => void) | null>(null)
  const silentAudioTrackRef = useRef<MediaStreamTrack | null>(null)
  const localTracksRef = useRef<Record<MediaSlot, MediaStreamTrack | null>>({
    microphone: null,
    camera: null,
    screen: null,
  })

  const updateSpeakingState = useCallback((id: string, speaking: boolean) => {
    setSpeakingParticipantIds((current) => {
      if (current.has(id) === speaking) return current
      const updated = new Set(current)
      if (speaking) updated.add(id)
      else updated.delete(id)
      return updated
    })
  }, [])

  const reportAudioMonitorError = useCallback((cause: unknown) => {
    setError(cause instanceof Error
      ? `Could not detect call audio activity: ${cause.message}`
      : 'Could not detect call audio activity.')
  }, [])

  useEffect(() => {
    const client = clientRef.current
    if (!isSeated || !client?.connected || connection !== 'connected') return
    const activeClient = client
    let audioContext: AudioContext | null = null
    let silentAudioTrack: MediaStreamTrack | null = null
    if (joined) {
      try {
        audioContext = new AudioContext()
        silentAudioTrack = audioContext.createMediaStreamDestination().stream.getAudioTracks()[0] ?? null
        if (!silentAudioTrack) throw new Error('No silent call audio track was created.')
      } catch (cause) {
        if (audioContext) void audioContext.close()
        const message = cause instanceof Error
          ? `Could not prepare call audio: ${cause.message}`
          : 'Could not prepare call audio.'
        window.setTimeout(() => setError(message), 0)
        return
      }
      silentAudioTrackRef.current = silentAudioTrack
    }
    const localTracks = localTracksRef.current
    if (silentAudioTrack && (!localTracks.microphone || localTracks.microphone.readyState === 'ended')) {
      localTracks.microphone = silentAudioTrack
    }

    const baseDestination = `/topic/rooms/${roomId}/tables/${tableId}/calls`
    const appDestination = `/app/rooms/${roomId}/tables/${tableId}/calls`
    const snapshotDestination = `${baseDestination}/state/${participantId}`
    const peerConnections = peerConnectionsRef.current
    let receivedLiveState = false

    function sendSignal(
      targetParticipantId: string,
      signal: {
        kind: 'description' | 'candidate' | 'renegotiate'
        descriptionType?: 'offer' | 'answer' | 'renegotiate'
        sdp?: string
        candidate?: string
        sdpMid?: string | null
        sdpMLineIndex?: number | null
      },
    ) {
      if (!activeClient.connected) return false
      activeClient.publish({
        destination: `${appDestination}/signal`,
        body: JSON.stringify({ ...signal, targetParticipantId }),
      })
      return true
    }

    function stopOfferRetry(peer: PeerState) {
      if (peer.offerRetryTimer === null) return
      window.clearInterval(peer.offerRetryTimer)
      peer.offerRetryTimer = null
    }

    function resendLocalCandidates(peerId: string, peer: PeerState) {
      for (const candidate of peer.localCandidates) {
        sendSignal(peerId, {
          kind: 'candidate',
          candidate: candidate.candidate,
          sdpMid: candidate.sdpMid,
          sdpMLineIndex: candidate.sdpMLineIndex,
        })
      }
    }

    function startOffer(peerId: string, peer: PeerState, force = false) {
      if (participantId.localeCompare(peerId) > 0 && !force) return
      if (peer.offerStarted || peer.connection.signalingState !== 'stable') {
        if (force) peer.renegotiationRequested = true
        return
      }
      peer.renegotiationRequested = false
      peer.offerStarted = true
      void (async () => {
        try {
          const offer = await peer.connection.createOffer()
          await peer.connection.setLocalDescription(offer)
          const description = peer.connection.localDescription
          if (!description?.sdp || description.type !== 'offer') {
            throw new Error('The call offer could not be created.')
          }
          if (!sendSignal(peerId, {
            kind: 'description',
            descriptionType: 'offer',
            sdp: description.sdp,
          })) {
            throw new Error('Call signaling is not connected.')
          }
          resendLocalCandidates(peerId, peer)
          let retries = 0
          peer.offerRetryTimer = window.setInterval(() => {
            if (peer.connection.signalingState !== 'have-local-offer') {
              stopOfferRetry(peer)
              return
            }
            if (retries >= 10) {
              stopOfferRetry(peer)
              peer.offerStarted = false
              setError('The other participant did not answer the call connection.')
              return
            }
            retries += 1
            const currentDescription = peer.connection.localDescription
            if (currentDescription?.type === 'offer' && currentDescription.sdp) {
              sendSignal(peerId, {
                kind: 'description',
                descriptionType: 'offer',
                sdp: currentDescription.sdp,
              })
              resendLocalCandidates(peerId, peer)
            }
          }, 750)
        } catch (cause) {
          peer.offerStarted = false
          setError(cause instanceof Error ? cause.message : 'Could not negotiate a peer connection.')
        }
      })()
    }

    function requestRenegotiation() {
      for (const [peerId, peer] of peerConnections) {
        if (participantId.localeCompare(peerId) < 0) {
          startOffer(peerId, peer, true)
        } else if (!sendSignal(peerId, {
          kind: 'renegotiate',
          descriptionType: 'renegotiate',
        })) {
          setError('Call signaling is not connected.')
        }
      }
    }

    renegotiateRef.current = requestRenegotiation

    function createPeer(peerId: string): PeerState {
      const existing = peerConnections.get(peerId)
      if (existing) return existing
      const microphoneTrack = localTracks.microphone ?? silentAudioTrack
      if (!microphoneTrack) throw new Error('The call audio track is not ready.')
      const turnUrl = import.meta.env.VITE_TURN_URL
      const turnUsername = import.meta.env.VITE_TURN_USERNAME
      const turnCredential = import.meta.env.VITE_TURN_CREDENTIAL
      const turnServer = turnUrl
        ? [{
          urls: turnUrl,
          username: turnUsername,
          credential: turnCredential,
        }]
        : import.meta.env.DEV
          ? [{ urls: 'turn:127.0.0.1:3478?transport=tcp', username: 'orbbit-dev', credential: 'orbbit-dev' }]
          : []
      const iceServers = import.meta.env.DEV
          ? turnServer
          : [{ urls: 'stun:stun.l.google.com:19302' }, ...turnServer]
      const peerConnection = new RTCPeerConnection({
          iceServers,
        iceTransportPolicy: import.meta.env.DEV && turnServer.length > 0 ? 'relay' : 'all',
      })
      const transceivers: Record<MediaSlot, RTCRtpTransceiver> = {
        microphone: peerConnection.addTransceiver(microphoneTrack, { direction: 'sendrecv' }),
        camera: peerConnection.addTransceiver('video', { direction: 'sendrecv' }),
        screen: peerConnection.addTransceiver('video', { direction: 'sendrecv' }),
      }
      const senders: Record<MediaSlot, RTCRtpSender> = {
        microphone: transceivers.microphone.sender,
        camera: transceivers.camera.sender,
        screen: transceivers.screen.sender,
      }
      const peer: PeerState = {
        connection: peerConnection,
        senders,
        transceivers,
        pendingCandidates: [],
        localCandidates: [],
        receivedCandidateKeys: new Set(),
        offerRetryTimer: null,
        offerStarted: false,
        renegotiationRequested: false,
        lastRemoteOfferSdp: null,
        answerReady: false,
        iceCandidateErrorCode: null,
        iceCandidateErrorServer: null,
      }
      peerConnections.set(peerId, peer)

      for (const slot of Object.keys(senders) as MediaSlot[]) {
        const track = localTracks[slot]
        if (track && slot !== 'microphone') void senders[slot].replaceTrack(track)
      }

      peerConnection.onicecandidate = (event) => {
        if (!event.candidate) return
        const candidate = event.candidate.toJSON()
        peer.localCandidates.push(candidate)
        sendSignal(peerId, {
          kind: 'candidate',
          candidate: candidate.candidate,
          sdpMid: candidate.sdpMid,
          sdpMLineIndex: candidate.sdpMLineIndex,
        })
      }
      peerConnection.onicecandidateerror = (event) => {
        peer.iceCandidateErrorCode = event.errorCode
        const url = event.url.toLowerCase()
        peer.iceCandidateErrorServer = url.startsWith('turn:')
          ? 'TURN'
          : url.startsWith('stun:')
            ? 'STUN'
            : 'other'
      }
      peerConnection.onconnectionstatechange = () => {
        if (peerConnection.connectionState === 'connected') {
          stopOfferRetry(peer)
        } else if (peerConnection.connectionState === 'failed') {
          stopOfferRetry(peer)
          setError('The call connection failed. This network may require a TURN relay.')
        }
      }
      peerConnection.ontrack = (event) => {
        const trackStream = event.streams[0] ?? new MediaStream([event.track])
        const mediaKey = `${peerId}:${event.track.id}`
        const mediaEntry = {
          stream: trackStream,
          kind: event.track.kind as 'audio' | 'video',
          participantId: peerId,
          slot: event.track.kind === 'video' && event.transceiver === peer.transceivers.screen
            ? 'screen' as const
            : 'camera' as const,
          active: event.track.kind === 'audio' || !event.track.muted,
        }
        setRemoteMedia((current) => new Map(current).set(mediaKey, mediaEntry))
        event.track.addEventListener('unmute', () => {
          setRemoteMedia((current) => {
            const existing = current.get(mediaKey)
            if (!existing) return current
            return new Map(current).set(mediaKey, { ...existing, active: true })
          })
        })
        event.track.addEventListener('mute', () => {
          setRemoteMedia((current) => {
            const existing = current.get(mediaKey)
            if (!existing) return current
            return new Map(current).set(mediaKey, { ...existing, active: false })
          })
        })
        event.track.addEventListener('ended', () => {
          setRemoteMedia((current) => {
            const updated = new Map(current)
            updated.delete(mediaKey)
            return updated
          })
        }, { once: true })
      }
      peerConnection.onnegotiationneeded = () => startOffer(peerId, peer)
      if (participantId.localeCompare(peerId) < 0) startOffer(peerId, peer)
      return peer
    }

    async function handleSignal(event: CallEvent) {
      if (!event.fromParticipantId || event.toParticipantId !== participantId) return
      const peer = createPeer(event.fromParticipantId)
      if (event.kind === 'signal' && event.descriptionType === 'renegotiate') {
        if (participantId.localeCompare(event.fromParticipantId) < 0) {
          startOffer(event.fromParticipantId, peer, true)
        }
        return
      }
      if (event.descriptionType === 'answer' && peer.connection.signalingState !== 'have-local-offer') return
      if (event.descriptionType === 'offer' && event.sdp === peer.lastRemoteOfferSdp) {
        const answer = peer.connection.localDescription
        if (peer.answerReady && answer?.type === 'answer' && answer.sdp) {
          sendSignal(event.fromParticipantId, {
            kind: 'description',
            descriptionType: 'answer',
            sdp: answer.sdp,
          })
          resendLocalCandidates(event.fromParticipantId, peer)
        }
        return
      }
      if (event.descriptionType === 'offer') {
        peer.lastRemoteOfferSdp = event.sdp ?? null
        peer.answerReady = false
      }
      try {
        if (event.kind === 'signal'
          && (event.descriptionType === 'offer' || event.descriptionType === 'answer')
          && event.sdp) {
          await peer.connection.setRemoteDescription({
            type: event.descriptionType,
            sdp: event.sdp,
          })
          if (event.descriptionType === 'answer') {
            stopOfferRetry(peer)
            peer.offerStarted = false
          }
          for (const candidate of peer.pendingCandidates.splice(0)) {
            await peer.connection.addIceCandidate(candidate)
          }
          if (event.descriptionType === 'answer' && peer.renegotiationRequested) {
            startOffer(event.fromParticipantId, peer, true)
          }
          if (event.descriptionType === 'offer') {
            const localAnswer = await peer.connection.createAnswer()
            await peer.connection.setLocalDescription(localAnswer)
            const answer = peer.connection.localDescription
            if (!answer?.sdp || answer.type !== 'answer') {
              throw new Error('The call answer could not be created.')
            }
            peer.answerReady = true
            if (!sendSignal(event.fromParticipantId, {
              kind: 'description',
              descriptionType: 'answer',
              sdp: answer.sdp,
            })) {
              throw new Error('Call signaling is not connected.')
            }
            resendLocalCandidates(event.fromParticipantId, peer)
            if (peer.renegotiationRequested) {
              startOffer(event.fromParticipantId, peer, true)
            }
          }
        } else if (event.kind === 'signal' && event.candidate) {
          const candidate: RTCIceCandidateInit = {
            candidate: event.candidate,
            sdpMid: event.sdpMid,
            sdpMLineIndex: event.sdpMLineIndex,
          }
          const candidateKey = `${candidate.sdpMid ?? ''}:${candidate.sdpMLineIndex ?? ''}:${candidate.candidate}`
          if (peer.receivedCandidateKeys.has(candidateKey)) return
          if (peer.connection.remoteDescription) {
            await peer.connection.addIceCandidate(candidate)
          } else {
            peer.pendingCandidates.push(candidate)
          }
          peer.receivedCandidateKeys.add(candidateKey)
        }
      } catch (cause) {
        if (event.descriptionType === 'offer') {
          peer.lastRemoteOfferSdp = null
          peer.answerReady = false
        }
        setError(cause instanceof Error ? cause.message : 'Could not connect to a call participant.')
      }
    }

    function handleState(event: CallEvent) {
      const ids = event.participantIds ?? []
      setParticipantIds(ids)
      setParticipants(event.participants ?? (ids.includes(participantId)
        ? [{ participantId, displayName: participantName, color: participantColor }]
        : []))
      if (!joined) return
      if (ids.includes(participantId) && !signalSubscriptionRef.current) {
        signalSubscriptionRef.current = activeClient.subscribe(
          `${baseDestination}/${participantId}`,
          (frame) => {
            try {
              void handleSignal(JSON.parse(frame.body) as CallEvent)
            } catch {
              setError('The call server sent an unreadable signal.')
            }
          },
        )
      }
      const remoteIds = new Set(ids.filter((id) => id !== participantId))
      for (const [peerId, peer] of peerConnections) {
        if (!remoteIds.has(peerId)) {
          stopOfferRetry(peer)
          peer.connection.close()
          peerConnections.delete(peerId)
          setRemoteMedia((current) => {
            const updated = new Map(current)
            for (const mediaKey of updated.keys()) {
              if (mediaKey.startsWith(`${peerId}:`)) updated.delete(mediaKey)
            }
            return updated
          })
        }
      }
      remoteIds.forEach((peerId) => createPeer(peerId))
    }

    participantsSubscriptionRef.current = activeClient.subscribe(baseDestination, (frame) => {
      try {
        receivedLiveState = true
        handleState(JSON.parse(frame.body) as CallEvent)
      } catch {
        setError('The call server sent an unreadable update.')
      }
    })
    const stateSubscription = !joined
      ? activeClient.subscribe(snapshotDestination, (frame) => {
        try {
          if (!receivedLiveState) handleState(JSON.parse(frame.body) as CallEvent)
        } catch {
          setError('The call server sent an unreadable snapshot.')
        }
      })
      : null
    if (joined) {
      activeClient.publish({
        destination: `${appDestination}/join`,
        body: JSON.stringify({ participantId }),
      })
    } else {
      activeClient.publish({
        destination: `${appDestination}/state`,
        body: JSON.stringify({ requestId: participantId }),
      })
    }

    return () => {
      participantsSubscriptionRef.current?.unsubscribe()
      participantsSubscriptionRef.current = null
      stateSubscription?.unsubscribe()
      signalSubscriptionRef.current?.unsubscribe()
      signalSubscriptionRef.current = null
      if (renegotiateRef.current === requestRenegotiation) renegotiateRef.current = null
      if (joined && activeClient.connected) {
        activeClient.publish({ destination: `${appDestination}/leave`, body: '{}' })
      }
      for (const peer of peerConnections.values()) {
        stopOfferRetry(peer)
        peer.connection.close()
      }
      peerConnections.clear()
      if (silentAudioTrack) {
        silentAudioTrack.stop()
        if (silentAudioTrackRef.current === silentAudioTrack) silentAudioTrackRef.current = null
      }
      if (audioContext) void audioContext.close()
      setRemoteMedia(new Map())
    }
  }, [
    clientRef,
    connection,
    isSeated,
    joined,
    participantColor,
    participantId,
    participantName,
    roomId,
    tableId,
  ])

  useEffect(() => {
    if (!joined) return

    let stopped = false
    let polling = false

    async function readPeerAudioDiagnostics() {
      if (polling) return
      polling = true
      try {
        const entries = await Promise.all(
          [...peerConnectionsRef.current.entries()].map(async ([peerId, peer]) => {
            let audioBytesSent = 0
            let audioBytesReceived = 0
            let localCandidateCount = 0
            let remoteCandidateCount = 0
            let outboundAudioReportCount = 0
            let inboundAudioReportCount = 0
            let inboundAudioLevel: number | null = null
            let outboundAudioLevel: number | null = null
            const stats = await peer.connection.getStats()
            stats.forEach((stat) => {
              if (stat.type === 'local-candidate') localCandidateCount += 1
              if (stat.type === 'remote-candidate') remoteCandidateCount += 1
              const mediaType = ('kind' in stat && stat.kind)
                || ('mediaType' in stat && stat.mediaType)
              if (mediaType !== 'audio') return
              if (stat.type === 'inbound-rtp') {
                inboundAudioReportCount += 1
                audioBytesReceived += stat.bytesReceived ?? 0
                inboundAudioLevel = typeof stat.audioLevel === 'number' ? stat.audioLevel : null
              } else if (stat.type === 'outbound-rtp') {
                outboundAudioReportCount += 1
                audioBytesSent += stat.bytesSent ?? 0
                outboundAudioLevel = typeof stat.audioLevel === 'number' ? stat.audioLevel : null
              }
            })
            const audioTrack = peer.senders.microphone.track
            return [peerId, {
              connectionState: peer.connection.connectionState,
              iceConnectionState: peer.connection.iceConnectionState,
              iceGatheringState: peer.connection.iceGatheringState,
              signalingState: peer.connection.signalingState,
              localDescriptionType: peer.connection.localDescription?.type ?? null,
              remoteDescriptionType: peer.connection.remoteDescription?.type ?? null,
              localCandidateCount,
              remoteCandidateCount,
              iceCandidateErrorCode: peer.iceCandidateErrorCode,
              iceCandidateErrorServer: peer.iceCandidateErrorServer,
              audioSenderTrackSource: audioTrack === silentAudioTrackRef.current
                ? 'silence'
                : audioTrack
                  ? 'microphone'
                  : 'none',
              audioSenderTrackState: audioTrack?.readyState ?? 'none',
              audioSenderTrackEnabled: audioTrack?.enabled ?? false,
              audioTransceiverDirection: peer.transceivers.microphone.direction,
              audioCurrentDirection: peer.transceivers.microphone.currentDirection,
              outboundAudioReportCount,
              inboundAudioReportCount,
              audioBytesSent,
              audioBytesReceived,
              inboundAudioLevel,
              outboundAudioLevel,
            }] as const
          }),
        )
        if (stopped) return
        setPeerAudioDiagnostics(new Map(entries))
        setDiagnosticsError('')
      } catch (cause) {
        if (!stopped) {
          setDiagnosticsError(cause instanceof Error
            ? `Could not read call diagnostics: ${cause.message}`
            : 'Could not read call diagnostics.')
        }
      } finally {
        polling = false
      }
    }

    void readPeerAudioDiagnostics()
    const intervalId = window.setInterval(() => void readPeerAudioDiagnostics(), 1000)
    return () => {
      stopped = true
      window.clearInterval(intervalId)
    }
  }, [joined])

  useEffect(() => {
    return () => {
      for (const track of Object.values(localTracksRef.current)) track?.stop()
      localTracksRef.current = { microphone: null, camera: null, screen: null }
    }
  }, [])

  async function replaceTrack(slot: MediaSlot, track: MediaStreamTrack | null) {
    const nextTrack = slot === 'microphone' ? track ?? silentAudioTrackRef.current : track
    localTracksRef.current[slot] = nextTrack
    await Promise.all([...peerConnectionsRef.current.values()].map((peer) => peer.senders[slot].replaceTrack(nextTrack)))
  }

  async function toggleMicrophone() {
    setError('')
    if (microphoneOn) {
      const track = localTracksRef.current.microphone
      if (track) {
        track.stop()
        await replaceTrack('microphone', null)
      }
      setMicrophoneStream(null)
      setMicrophoneOn(false)
      return
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true })
      const track = stream.getAudioTracks()[0]
      if (!track) throw new Error('No microphone track was found.')
      await replaceTrack('microphone', track)
      setMicrophoneStream(stream)
      setMicrophoneOn(true)
      renegotiateRef.current?.()
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Could not access the microphone.')
    }
  }

  async function toggleCamera() {
    setError('')
    if (cameraOn) {
      const track = localTracksRef.current.camera
      if (track) {
        track.stop()
        await replaceTrack('camera', null)
      }
      setCameraStream(null)
      setCameraOn(false)
      return
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: true })
      const track = stream.getVideoTracks()[0]
      if (!track) throw new Error('No camera track was found.')
      await replaceTrack('camera', track)
      setCameraStream(stream)
      setCameraOn(true)
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Could not access the camera.')
    }
  }

  async function toggleScreenShare() {
    setError('')
    if (screenOn) {
      const track = localTracksRef.current.screen
      if (track) {
        track.stop()
        await replaceTrack('screen', null)
      }
      setScreenStream(null)
      setScreenOn(false)
      return
    }
    try {
      const stream = await navigator.mediaDevices.getDisplayMedia({ video: true })
      const track = stream.getVideoTracks()[0]
      if (!track) throw new Error('No screen-share track was found.')
      track.addEventListener('ended', () => {
        void replaceTrack('screen', null)
        setScreenStream(null)
        setScreenOn(false)
      }, { once: true })
      await replaceTrack('screen', track)
      setScreenStream(stream)
      setScreenOn(true)
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Could not share your screen.')
    }
  }

  const visibleParticipants = joined && !participants.some(
    (participant) => participant.participantId === participantId,
  )
    ? [...participants, { participantId, displayName: participantName, color: participantColor }]
    : participants
  const visibleParticipantCount = Math.max(participantIds.length, joined ? 1 : 0)

  return (
    <section className="table-call-panel" aria-label="Table voice call">
      <div className="table-call-heading">
        <div>
          <p className="map-kicker">TABLE VOICE CHANNEL</p>
          <h2>{joined ? 'You are in the call' : 'Connecting to the call'}</h2>
        </div>
        <span className="call-participant-count">{visibleParticipantCount} in call</span>
      </div>
      {joined ? (
        <div className="call-controls">
          <button type="button" className={microphoneOn ? 'call-control call-control--active' : 'call-control'} onClick={toggleMicrophone}>
            {microphoneOn ? 'Turn mic off' : 'Turn mic on'}
          </button>
          <button type="button" className={cameraOn ? 'call-control call-control--active' : 'call-control'} onClick={toggleCamera}>
            {cameraOn ? 'Turn camera off' : 'Turn camera on'}
          </button>
          <button type="button" className={screenOn ? 'call-control call-control--active' : 'call-control'} onClick={toggleScreenShare}>
            {screenOn ? 'Stop sharing' : 'Share screen'}
          </button>
        </div>
      ) : (
        <p className="call-connecting" role="status">Connecting to the table voice channel…</p>
      )}
      {joined && (
        <div className="call-video-grid">
          {visibleParticipants.map((participant) => {
            const isYou = participant.participantId === participantId
            const displayName = isYou ? participantName : participant.displayName
            const isSpeaking = speakingParticipantIds.has(participant.participantId)
            const camera = isYou
              ? cameraStream
              : [...remoteMedia.values()].find((entry) =>
                entry.participantId === participant.participantId
                && entry.slot === 'camera'
                && entry.kind === 'video'
                && entry.active,
              )?.stream ?? null
            return (
              <div
                className={`call-participant-card ${isSpeaking ? 'call-participant-card--speaking' : ''}`}
                key={participant.participantId}
              >
                {camera
                  ? <StreamVideo stream={camera} label={`${displayName}'s camera`} muted={isYou} />
                  : <div
                    className={`call-participant-avatar ${isSpeaking ? 'call-participant-avatar--speaking' : ''}`}
                    style={{ backgroundColor: isYou ? participantColor : participant.color }}
                  >
                    {displayName.slice(0, 1).toUpperCase()}
                  </div>}
                <span className="call-participant-name">{displayName}{isYou ? ' (you)' : ''}</span>
              </div>
            )
          })}
          {screenStream && (
            <div className="call-screen-card">
              <StreamVideo stream={screenStream} label="Your shared screen" muted />
              <span className="call-participant-name">Your screen</span>
            </div>
          )}
          {[...remoteMedia.entries()]
            .filter(([, entry]) => entry.kind === 'audio')
            .map(([mediaKey, mediaEntry]) => (
              <StreamAudio
                key={mediaKey}
                stream={mediaEntry.stream}
                participantId={mediaEntry.participantId}
                onSpeakingChange={updateSpeakingState}
                onError={reportAudioMonitorError}
              />
            ))}
          {[...remoteMedia.entries()]
            .filter(([, entry]) => entry.kind === 'video' && entry.slot === 'screen' && entry.active)
            .map(([mediaKey, mediaEntry]) => {
              const screenOwner = participants.find((participant) =>
                participant.participantId === mediaEntry.participantId,
              )
              return (
                <div className="call-screen-card" key={mediaKey}>
                  <StreamVideo
                    stream={mediaEntry.stream}
                    label={`${screenOwner?.displayName ?? 'Student'}'s shared screen`}
                    muted
                  />
                  <span className="call-participant-name">{screenOwner?.displayName ?? 'Student'}'s screen</span>
                </div>
              )
            })}
          {microphoneStream && (
            <AudioLevelMonitor
              stream={microphoneStream}
              participantId={participantId}
              onSpeakingChange={updateSpeakingState}
              onError={reportAudioMonitorError}
            />
          )}
        </div>
      )}
      {joined && (
        <section className="call-audio-diagnostics" aria-label="Temporary call audio diagnostics">
          <p className="map-kicker">CALL AUDIO DIAGNOSTICS</p>
          {peerAudioDiagnostics.size === 0 && <p>Waiting for peer audio statistics.</p>}
          {[...peerAudioDiagnostics.entries()].map(([peerId, diagnostic]) => {
            const name = participants.find((participant) => participant.participantId === peerId)?.displayName
              ?? 'Remote participant'
            return (
              <div className="call-audio-diagnostic" key={peerId}>
                <strong>{name}</strong>
                <span>
                  Connection {diagnostic.connectionState}; ICE {diagnostic.iceConnectionState};
                  {' '}gathering {diagnostic.iceGatheringState}; signaling {diagnostic.signalingState}
                </span>
                <span>
                  SDP {diagnostic.localDescriptionType ?? 'none'} / {diagnostic.remoteDescriptionType ?? 'none'};
                  {' '}candidates {diagnostic.localCandidateCount} local / {diagnostic.remoteCandidateCount} remote;
                  {' '}ICE error {diagnostic.iceCandidateErrorCode
                    ? `${diagnostic.iceCandidateErrorCode} (${diagnostic.iceCandidateErrorServer ?? 'unknown'})`
                    : 'none'}
                </span>
                <span>
                  Microphone sender {diagnostic.audioSenderTrackSource} track {diagnostic.audioSenderTrackState}
                  {diagnostic.audioSenderTrackEnabled ? ' enabled' : ' disabled'};
                  {' '}direction {diagnostic.audioTransceiverDirection}
                  / {diagnostic.audioCurrentDirection ?? 'pending'};
                  {' '}audio RTP reports {diagnostic.outboundAudioReportCount} out / {diagnostic.inboundAudioReportCount} in
                </span>
                <span>
                  Audio sent {formatAudioBytes(diagnostic.audioBytesSent)}
                  {' '}({formatAudioLevel(diagnostic.outboundAudioLevel)})
                  {' · '}received {formatAudioBytes(diagnostic.audioBytesReceived)}
                  {' '}({formatAudioLevel(diagnostic.inboundAudioLevel)})
                </span>
              </div>
            )
          })}
          {diagnosticsError && <p className="error-message" role="alert">{diagnosticsError}</p>}
        </section>
      )}
      <p className="chat-note">
        Calls connect directly between seated participants, which may expose network connection details.
        Microphone and camera start off; restrictive networks may need a TURN relay.
      </p>
      {error && <p className="error-message" role="alert">{error}</p>}
    </section>
  )
}

function formatAudioBytes(bytes: number) {
  return bytes < 1024 ? `${bytes} B` : `${(bytes / 1024).toFixed(1)} KB`
}

function formatAudioLevel(level: number | null) {
  return level === null ? 'level n/a' : `level ${level.toFixed(3)}`
}

function StreamVideo({ stream, label, muted = false }: { stream: MediaStream; label: string; muted?: boolean }) {
  const videoRef = useRef<HTMLVideoElement | null>(null)
  useEffect(() => {
    if (videoRef.current) videoRef.current.srcObject = stream
  }, [stream])
  return <video ref={videoRef} className="call-video" autoPlay playsInline muted={muted} aria-label={label} />
}

function StreamAudio({
  stream,
  participantId,
  onSpeakingChange,
  onError,
}: {
  stream: MediaStream
  participantId: string
  onSpeakingChange: (participantId: string, speaking: boolean) => void
  onError: (cause: unknown) => void
}) {
  return (
    <div className="call-audio-track" aria-label="Call participant audio">
      <AudioLevelMonitor
        stream={stream}
        participantId={participantId}
        onSpeakingChange={onSpeakingChange}
        onError={onError}
        output
      />
    </div>
  )
}

function AudioLevelMonitor({
  stream,
  participantId,
  onSpeakingChange,
  onError,
  output = false,
}: {
  stream: MediaStream
  participantId: string
  onSpeakingChange: (participantId: string, speaking: boolean) => void
  onError: (cause: unknown) => void
  output?: boolean
}) {
  const [outputState, setOutputState] = useState<AudioContextState | 'starting'>(output ? 'starting' : 'running')
  const [audioLevel, setAudioLevel] = useState(0)
  const audioContextRef = useRef<AudioContext | null>(null)

  const enableOutput = useCallback(async () => {
    const audioContext = audioContextRef.current
    if (!audioContext) return
    try {
      await audioContext.resume()
      setOutputState(audioContext.state)
    } catch (cause) {
      onError(cause)
    }
  }, [onError])

  useEffect(() => {
    let audioContext: AudioContext | null = null
    let updateOutputState: (() => void) | null = null
    let sampleInterval = 0
    let lastLevelUpdate = 0
    let previousSpeaking = false
    let disposed = false

    async function monitor() {
      try {
        audioContext = new AudioContext()
        audioContextRef.current = audioContext
        updateOutputState = () => setOutputState(audioContext?.state ?? 'closed')
        const source = audioContext.createMediaStreamSource(stream)
        const analyser = audioContext.createAnalyser()
        const outputGain = audioContext.createGain()
        analyser.fftSize = 512
        const samples = new Uint8Array(analyser.fftSize)
        outputGain.gain.value = output ? 1 : 0
        source.connect(analyser)
        source.connect(outputGain)
        outputGain.connect(audioContext.destination)
        audioContext.addEventListener('statechange', updateOutputState)
        updateOutputState()
        if (audioContext.state === 'suspended') await audioContext.resume()
        if (disposed) return

        sampleInterval = window.setInterval(() => {
          analyser.getByteTimeDomainData(samples)
          let sumSquares = 0
          for (const sample of samples) {
            const normalized = (sample - 128) / 128
            sumSquares += normalized * normalized
          }
          const level = Math.sqrt(sumSquares / samples.length)
          const now = performance.now()
          if (output && now - lastLevelUpdate >= 500) {
            lastLevelUpdate = now
            setAudioLevel(level)
          }
          const speaking = previousSpeaking ? level > 0.025 : level > 0.045
          if (speaking !== previousSpeaking) {
            previousSpeaking = speaking
            onSpeakingChange(participantId, speaking)
          }
        }, 100)
      } catch (cause) {
        if (!disposed) onError(cause)
      }
    }

    void monitor()
    return () => {
      disposed = true
      window.clearInterval(sampleInterval)
      onSpeakingChange(participantId, false)
      if (audioContext) {
        if (updateOutputState) audioContext.removeEventListener('statechange', updateOutputState)
        if (audioContextRef.current === audioContext) audioContextRef.current = null
        if (audioContext.state !== 'closed') void audioContext.close()
      }
    }
  }, [onError, onSpeakingChange, output, participantId, stream])

  if (!output) return null
  return (
    <div className="call-audio-output-status">
      <span>Output {outputState}; incoming level {audioLevel.toFixed(3)}</span>
      {outputState !== 'running' && (
        <button type="button" className="call-audio-enable" onClick={() => void enableOutput()}>
          Enable call audio
        </button>
      )}
    </div>
  )
}
