import 'leaflet/dist/leaflet.css'

import { useEffect, useEffectEvent, useRef, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import * as L from 'leaflet'
import { CaptureViewButton } from '../components/common/CaptureViewButton'
import { ConfirmationModal } from '../components/common/ConfirmationModal'
import { getApiErrorMessage, mapApi, type MapEntityDTO, type MapViewSettingsDTO } from '../api/client'
import { useStompSubscription } from '../hooks/useStompSubscription'
import { isMapEntityPayload } from '../validators/map'

const DEFAULT_VIEW: MapViewSettingsDTO = {
  latitude: 43.048,
  longitude: -76.147,
  zoom: 7,
}

const TRACK_HISTORY_OPTIONS = [1, 2, 3, 4, 5, 6, 7, 8, 9, 10]

function viewKey(view: MapViewSettingsDTO) {
  return `${view.latitude.toFixed(6)}:${view.longitude.toFixed(6)}:${view.zoom}`
}

type PositionedMapEntity = MapEntityDTO & { latitude: number; longitude: number }

type EntityLayerEntry = {
  marker: L.CircleMarker | null
  polyline: L.Polyline | null
}

type DeleteConfirmState =
  | {
      kind: 'selected'
      id: string
      label: string
      trigger: HTMLButtonElement | null
    }
  | {
      kind: 'all'
      count: number
      trigger: HTMLButtonElement | null
    }

function hasCoordinates(entity: MapEntityDTO): entity is PositionedMapEntity {
  return entity.latitude !== null && entity.longitude !== null
}

function getEntityCoordinates(entity: MapEntityDTO): L.LatLngTuple | null {
  if (!hasCoordinates(entity)) {
    return null
  }

  return [entity.latitude, entity.longitude]
}

function formatTimestamp(timestampMs: number) {
  const date = new Date(timestampMs)
  if (Number.isNaN(date.getTime())) {
    return 'Unknown'
  }

  return date.toLocaleString()
}

function createPopupContent(entity: MapEntityDTO) {
  const root = document.createElement('div')
  root.className = 'space-y-1'

  const title = document.createElement('div')
  title.className = 'font-semibold text-gray-900'
  title.textContent = entity.label
  root.appendChild(title)

  const protocol = document.createElement('div')
  protocol.className = 'text-xs text-gray-700'
  protocol.textContent = `Protocol: ${entity.protocol ?? 'Unknown'}`
  root.appendChild(protocol)

  const seen = document.createElement('div')
  seen.className = 'text-xs text-gray-700'
  seen.textContent = `Last seen: ${formatTimestamp(entity.lastSeen)}`
  root.appendChild(seen)

  if (entity.aliasIcon) {
    const icon = document.createElement('div')
    icon.className = 'text-xs text-gray-700'
    icon.textContent = `Icon: ${entity.aliasIcon}`
    root.appendChild(icon)
  }

  return root
}

function getEntityColor(entity: MapEntityDTO) {
  return entity.aliasColor?.trim() || '#3b82f6'
}

function getTrackCoordinates(entity: MapEntityDTO, trackHistoryLength: number) {
  return [...(entity.trackHistory ?? [])]
    .slice(0, trackHistoryLength)
    .reverse()
    .map((point) => [point.latitude, point.longitude] as L.LatLngExpression)
}

function applyMarkerStyle(marker: L.CircleMarker, color: string, isSelected: boolean) {
  marker.setStyle({
    color: isSelected ? '#f8fafc' : color,
    weight: isSelected ? 3 : 2,
    fillColor: color,
    fillOpacity: 0.9,
  })
  marker.setRadius(isSelected ? 9 : 7)
}

function applyPolylineStyle(polyline: L.Polyline, color: string, isSelected: boolean) {
  polyline.setStyle({
    color,
    weight: isSelected ? 4 : 2,
    opacity: isSelected ? 0.9 : 0.65,
  })
}

export function MapView() {
  const queryClient = useQueryClient()
  const captureRootRef = useRef<HTMLDivElement | null>(null)
  const containerRef = useRef<HTMLDivElement | null>(null)
  const mapRef = useRef<L.Map | null>(null)
  const layerRef = useRef<L.LayerGroup | null>(null)
  const [entities, setEntities] = useState<MapEntityDTO[]>([])
  const [selectedId, setSelectedId] = useState<string | null>(null)
  const [followId, setFollowId] = useState<string | null>(null)
  const [centerOnSelection, setCenterOnSelection] = useState(true)
  const [trackHistoryLength, setTrackHistoryLength] = useState(3)
  const [mutationError, setMutationError] = useState<string | null>(null)
  const [deleteConfirm, setDeleteConfirm] = useState<DeleteConfirmState | null>(null)
  const entityLayersRef = useRef<Map<string, EntityLayerEntry>>(new Map())
  const entityMapRef = useRef<Map<string, MapEntityDTO>>(new Map())
  const selectedIdRef = useRef<string | null>(null)
  const trackHistoryLengthRef = useRef(trackHistoryLength)
  const persistTimerRef = useRef<number | null>(null)
  const stagedEntitiesRef = useRef<MapEntityDTO[]>([])
  const reconcileTimerRef = useRef<number | null>(null)
  const lastPersistedViewRef = useRef(viewKey(DEFAULT_VIEW))
  const hasAppliedSavedViewRef = useRef(false)
  const hasReceivedStompRef = useRef(false)
  const lastPannedCoordsRef = useRef<L.LatLngTuple | null>(null)

  const {
    data: initialEntities = [],
    isLoading: isLoadingEntities,
    isFetching: isFetchingEntities,
    error: entitiesError,
    refetch: refetchEntities,
  } = useQuery({
    queryKey: ['map', 'entities'],
    queryFn: mapApi.getEntities,
    staleTime: 300_000,
    refetchOnWindowFocus: false,
  })

  const { data: savedView, isFetching: isFetchingView, refetch: refetchView } = useQuery({
    queryKey: ['map', 'view'],
    queryFn: mapApi.getView,
    staleTime: 300_000,
    refetchOnWindowFocus: false,
  })

  const updateViewMutation = useMutation({
    mutationFn: mapApi.updateView,
    onMutate: () => setMutationError(null),
    onSuccess: (view) => {
      lastPersistedViewRef.current = viewKey(view)
      queryClient.setQueryData(['map', 'view'], view)
    },
    onError: (error) => {
      setMutationError(getApiErrorMessage(error, 'Failed to save map view.'))
    },
  })

  const deleteEntityMutation = useMutation({
    mutationFn: (id: string) => mapApi.deleteEntity(id),
    onMutate: () => setMutationError(null),
    onSuccess: (_response, entityId) => {
      setEntities((current) => current.filter((entity) => entity.id !== entityId))
      setSelectedId((current) => current === entityId ? null : current)
      setFollowId((current) => current === entityId ? null : current)
      setDeleteConfirm(null)
      void queryClient.invalidateQueries({ queryKey: ['map', 'entities'] })
    },
    onError: (error) => {
      setMutationError(getApiErrorMessage(error, 'Failed to delete selected track.'))
    },
  })

  const deleteAllMutation = useMutation({
    mutationFn: () => mapApi.deleteAllEntities(),
    onMutate: () => setMutationError(null),
    onSuccess: () => {
      setEntities([])
      setSelectedId(null)
      setFollowId(null)
      setDeleteConfirm(null)
      void queryClient.invalidateQueries({ queryKey: ['map', 'entities'] })
    },
    onError: (error) => {
      setMutationError(getApiErrorMessage(error, 'Failed to delete all tracks.'))
    },
  })

  const persistView = useEffectEvent((view: MapViewSettingsDTO) => {
    updateViewMutation.mutate(view)
  })

  const handleMarkerClick = useEffectEvent((entityId: string, latLng: L.LatLng) => {
    setSelectedId(entityId)
    if (centerOnSelection && mapRef.current) {
      mapRef.current.panTo(latLng)
    }
  })

  const updateSelectionStyle = useEffectEvent((entityId: string | null, isSelected: boolean) => {
    if (!entityId) {
      return
    }

    const entry = entityLayersRef.current.get(entityId)
    const entity = entityMapRef.current.get(entityId)
    if (!entry || !entity) {
      return
    }

    const color = getEntityColor(entity)
    if (entry.marker) {
      applyMarkerStyle(entry.marker, color, isSelected)
      if (isSelected) {
        entry.marker.bringToFront()
      }
    }
    if (entry.polyline) {
      applyPolylineStyle(entry.polyline, color, isSelected)
    }
  })

  const reconcileEntityLayers = useEffectEvent((nextEntities: MapEntityDTO[]) => {
    const layerGroup = layerRef.current
    if (!layerGroup) {
      return
    }

    entityMapRef.current = new Map(nextEntities.map((entity) => [entity.id, entity]))
    const nextIds = new Set<string>()
    const currentSelectedId = selectedIdRef.current

    for (const entity of nextEntities) {
      nextIds.add(entity.id)

      const color = getEntityColor(entity)
      const isSelected = entity.id === currentSelectedId
      const coordinates = getEntityCoordinates(entity)
      const history = getTrackCoordinates(entity, trackHistoryLengthRef.current)
      const popupContent = createPopupContent(entity)
      let entry = entityLayersRef.current.get(entity.id)

      if (!entry) {
        entry = { marker: null, polyline: null }
        entityLayersRef.current.set(entity.id, entry)
      }

      if (history.length > 1) {
        if (entry.polyline) {
          entry.polyline.setLatLngs(history)
          applyPolylineStyle(entry.polyline, color, isSelected)
        } else {
          entry.polyline = L.polyline(history)
          applyPolylineStyle(entry.polyline, color, isSelected)
          entry.polyline.addTo(layerGroup)
        }
      } else if (entry.polyline) {
        entry.polyline.off()
        layerGroup.removeLayer(entry.polyline)
        entry.polyline = null
      }

      if (coordinates) {
        if (entry.marker) {
          entry.marker.setLatLng(coordinates)
          applyMarkerStyle(entry.marker, color, isSelected)
          if (entry.marker.getPopup()) {
            entry.marker.setPopupContent(popupContent)
          } else {
            entry.marker.bindPopup(popupContent)
          }
        } else {
          const marker = L.circleMarker(coordinates)
          applyMarkerStyle(marker, color, isSelected)
          marker.bindPopup(popupContent)
          marker.on('click', () => handleMarkerClick(entity.id, marker.getLatLng()))
          marker.addTo(layerGroup)
          entry.marker = marker
        }

        if (isSelected) {
          entry.marker.bringToFront()
        }
      } else if (entry.marker) {
        entry.marker.off()
        layerGroup.removeLayer(entry.marker)
        entry.marker = null
      }

      if (!entry.marker && !entry.polyline) {
        entityLayersRef.current.delete(entity.id)
      }
    }

    for (const [entityId, entry] of entityLayersRef.current.entries()) {
      if (nextIds.has(entityId)) {
        continue
      }

      if (entry.marker) {
        entry.marker.off()
        layerGroup.removeLayer(entry.marker)
      }
      if (entry.polyline) {
        entry.polyline.off()
        layerGroup.removeLayer(entry.polyline)
      }
      entityLayersRef.current.delete(entityId)
    }
  })

  useEffect(() => {
    if (hasReceivedStompRef.current) {
      return
    }

    setEntities(initialEntities)
  }, [initialEntities])

  useEffect(() => {
    trackHistoryLengthRef.current = trackHistoryLength
  }, [trackHistoryLength])

  useEffect(() => {
    if (selectedId && !entities.some((entity) => entity.id === selectedId)) {
      setSelectedId(null)
    }
    if (followId && !entities.some((entity) => entity.id === followId)) {
      setFollowId(null)
    }
  }, [entities, selectedId, followId])

  useEffect(() => {
    if (!containerRef.current || mapRef.current) {
      return undefined
    }

    const map = L.map(containerRef.current, {
      preferCanvas: true,
      zoomControl: true,
    }).setView([DEFAULT_VIEW.latitude, DEFAULT_VIEW.longitude], DEFAULT_VIEW.zoom)

    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; OpenStreetMap contributors',
    }).addTo(map)

    const layerGroup = L.layerGroup().addTo(map)
    mapRef.current = map
    layerRef.current = layerGroup

    const schedulePersist = () => {
      const liveMap = mapRef.current
      if (!liveMap) {
        return
      }

      const center = liveMap.getCenter()
      const nextView: MapViewSettingsDTO = {
        latitude: Number(center.lat.toFixed(6)),
        longitude: Number(center.lng.toFixed(6)),
        zoom: liveMap.getZoom(),
      }

      if (viewKey(nextView) === lastPersistedViewRef.current) {
        return
      }

      if (persistTimerRef.current !== null) {
        window.clearTimeout(persistTimerRef.current)
      }

      persistTimerRef.current = window.setTimeout(() => {
        persistView(nextView)
      }, 500)
    }

    map.on('moveend', schedulePersist)
    map.on('zoomend', schedulePersist)

    requestAnimationFrame(() => map.invalidateSize())

    return () => {
      if (persistTimerRef.current !== null) {
        window.clearTimeout(persistTimerRef.current)
      }
      if (reconcileTimerRef.current !== null) {
        window.clearTimeout(reconcileTimerRef.current)
        reconcileTimerRef.current = null
      }
      map.off('moveend', schedulePersist)
      map.off('zoomend', schedulePersist)
      layerGroup.clearLayers()
      map.remove()
      mapRef.current = null
      layerRef.current = null
      entityLayersRef.current.clear()
      entityMapRef.current.clear()
    }
  }, [])

  useEffect(() => {
    const map = mapRef.current
    if (!map || !savedView || hasAppliedSavedViewRef.current) {
      return
    }

    map.setView([savedView.latitude, savedView.longitude], savedView.zoom)
    lastPersistedViewRef.current = viewKey(savedView)
    hasAppliedSavedViewRef.current = true
  }, [savedView])

  useEffect(() => {
    stagedEntitiesRef.current = entities

    if (reconcileTimerRef.current !== null) {
      window.clearTimeout(reconcileTimerRef.current)
    }

    // Batch bursty entity updates from STOMP into one layer reconciliation pass.
    reconcileTimerRef.current = window.setTimeout(() => {
      reconcileTimerRef.current = null
      reconcileEntityLayers(stagedEntitiesRef.current)
    }, 40)

    return () => {
      if (reconcileTimerRef.current !== null) {
        window.clearTimeout(reconcileTimerRef.current)
        reconcileTimerRef.current = null
      }
    }
  }, [entities, reconcileEntityLayers])

  useEffect(() => {
    const layerGroup = layerRef.current
    if (!layerGroup) {
      return
    }

    for (const entity of entityMapRef.current.values()) {
      const entry = entityLayersRef.current.get(entity.id)
      if (!entry) {
        continue
      }

      const history = getTrackCoordinates(entity, trackHistoryLength)
      if (history.length > 1) {
        if (entry.polyline) {
          entry.polyline.setLatLngs(history)
        } else {
          entry.polyline = L.polyline(history)
          applyPolylineStyle(entry.polyline, getEntityColor(entity), entity.id === selectedIdRef.current)
          entry.polyline.addTo(layerGroup)
        }
      } else if (entry.polyline) {
        entry.polyline.off()
        layerGroup.removeLayer(entry.polyline)
        entry.polyline = null
      }
    }
  }, [trackHistoryLength])

  useEffect(() => {
    const previousSelectedId = selectedIdRef.current
    if (previousSelectedId === selectedId) {
      return
    }

    updateSelectionStyle(previousSelectedId, false)
    updateSelectionStyle(selectedId, true)
    selectedIdRef.current = selectedId
  }, [selectedId, updateSelectionStyle])

  useEffect(() => {
    lastPannedCoordsRef.current = null
  }, [followId])

  useEffect(() => {
    if (!followId) {
      lastPannedCoordsRef.current = null
      return
    }

    const followed = entities.find((entity) => entity.id === followId)
    const coordinates = followed ? getEntityCoordinates(followed) : null
    if (!coordinates) {
      lastPannedCoordsRef.current = null
      return
    }

    const [lat, lng] = coordinates
    const previous = lastPannedCoordsRef.current
    if (previous && previous[0] === lat && previous[1] === lng) {
      return
    }

    if (mapRef.current) {
      mapRef.current.panTo(coordinates)
      lastPannedCoordsRef.current = [lat, lng]
    }
  }, [entities, followId])

  useStompSubscription('/topic/map/entities', (message) => {
    try {
      const parsed: unknown = JSON.parse(message.body)

      if (!Array.isArray(parsed)) {
        console.warn('MapView: malformed /topic/map/entities payload - expected an array', parsed)
        return
      }

      const nextEntities = parsed.filter(isMapEntityPayload)

      if (nextEntities.length !== parsed.length) {
        console.warn('MapView: dropped malformed entity payload items', {
          received: parsed.length,
          accepted: nextEntities.length,
        })
      }

      hasReceivedStompRef.current = true
      setEntities(nextEntities)
      queryClient.setQueryData(['map', 'entities'], nextEntities)
    } catch (error) {
      console.warn('MapView: malformed /topic/map/entities payload', error)
    }
  })

  const selectedEntity = selectedId ? entities.find((entity) => entity.id === selectedId) ?? null : null
  const confirmBusy = deleteConfirm?.kind === 'all'
    ? deleteAllMutation.isPending
    : deleteEntityMutation.isPending
  const confirmError = deleteConfirm?.kind === 'all'
    ? (deleteAllMutation.isError ? 'Failed to delete all tracks.' : null)
    : (deleteEntityMutation.isError ? 'Failed to delete selected track.' : null)

  function handleOpenConfirmSelected(trigger: HTMLButtonElement | null) {
    if (!selectedEntity) {
      return
    }

    setDeleteConfirm({
      kind: 'selected',
      id: selectedEntity.id,
      label: selectedEntity.label,
      trigger,
    })
  }

  function handleOpenConfirmAll(trigger: HTMLButtonElement | null) {
    if (entities.length === 0) {
      return
    }

    setDeleteConfirm({
      kind: 'all',
      count: entities.length,
      trigger,
    })
  }

  function handleConfirmDelete() {
    if (!deleteConfirm) {
      return
    }

    if (deleteConfirm.kind === 'all') {
      deleteAllMutation.mutate()
      return
    }

    deleteEntityMutation.mutate(deleteConfirm.id)
  }

  function handleCancelConfirm() {
    setDeleteConfirm(null)
  }

  function handleRefreshMapData() {
    void refetchEntities()
    void refetchView()
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-bold text-white">Map</h1>
          <p className="text-sm text-gray-400">Live plottable entities with shared desktop/web track state.</p>
        </div>
        <div className="flex items-center gap-2 text-xs text-gray-400">
          <span>{entities.length} tracked</span>
          <button
            type="button"
            onClick={handleRefreshMapData}
            className="rounded bg-gray-800 px-2.5 py-1 text-xs font-medium text-white transition hover:bg-gray-700"
          >
            {(isFetchingEntities || isFetchingView) ? 'Refreshing…' : 'Refresh'}
          </button>
          <CaptureViewButton targetRef={captureRootRef} fileName="sdrtrunk-map-view" />
        </div>
      </div>

      <div className="flex flex-wrap items-center gap-3 rounded-xl border border-gray-800 bg-gray-900/70 px-4 py-3 text-sm">
        <label className="flex items-center gap-2 text-gray-300">
          <input
            type="checkbox"
            checked={centerOnSelection}
            onChange={(event) => setCenterOnSelection(event.target.checked)}
            className="rounded border-gray-700 bg-gray-950 text-blue-500"
          />
          Center on selection
        </label>

        <label className="flex items-center gap-2 text-gray-300">
          <span>Track history</span>
          <select
            value={trackHistoryLength}
            onChange={(event) => setTrackHistoryLength(Number(event.target.value))}
            className="rounded border border-gray-700 bg-gray-950 px-2 py-1 text-white"
          >
            {TRACK_HISTORY_OPTIONS.map((value) => (
              <option key={value} value={value}>{value}</option>
            ))}
          </select>
        </label>

        <button
          type="button"
          onClick={() => setFollowId((current) => current === selectedId ? null : selectedId)}
          disabled={!selectedEntity || !hasCoordinates(selectedEntity)}
          className="rounded bg-blue-600 px-3 py-1.5 font-medium text-white transition hover:bg-blue-500 disabled:cursor-not-allowed disabled:opacity-40"
        >
          {followId && followId === selectedId ? 'Unfollow Selected' : 'Follow Selected'}
        </button>

        <button
          type="button"
          onClick={(event) => handleOpenConfirmSelected(event.currentTarget)}
          disabled={!selectedEntity || deleteEntityMutation.isPending}
          className="rounded bg-red-700 px-3 py-1.5 font-medium text-white transition hover:bg-red-600 disabled:cursor-not-allowed disabled:opacity-40"
        >
          {deleteEntityMutation.isPending ? 'Deleting…' : 'Delete Selected'}
        </button>

        <button
          type="button"
          onClick={(event) => handleOpenConfirmAll(event.currentTarget)}
          disabled={entities.length === 0 || deleteAllMutation.isPending}
          className="rounded bg-gray-700 px-3 py-1.5 font-medium text-white transition hover:bg-gray-600 disabled:cursor-not-allowed disabled:opacity-40"
        >
          {deleteAllMutation.isPending ? 'Deleting…' : 'Delete All'}
        </button>
      </div>

      {mutationError && <p className="text-sm text-red-400">{mutationError}</p>}
      {entitiesError && <p className="text-sm text-red-400">{getApiErrorMessage(entitiesError, 'Failed to load map entities.')}</p>}

      <div ref={captureRootRef} data-capture-map-view className="grid min-h-[72vh] gap-4 lg:grid-cols-[22rem,minmax(0,1fr)]">
        <section className="flex min-h-0 flex-col rounded-2xl border border-gray-800 bg-gray-900/80">
          <div className="border-b border-gray-800 px-4 py-3">
            <h2 className="text-sm font-semibold uppercase tracking-wide text-gray-300">Tracked Entities</h2>
          </div>

          <div className="min-h-0 flex-1 overflow-y-auto p-2">
            {isLoadingEntities && entities.length === 0 ? (
              <p className="px-2 py-3 text-sm text-gray-500">Loading tracked entities…</p>
            ) : entities.length === 0 ? (
              <p className="px-2 py-3 text-sm text-gray-500">No plottable entities have been reported yet.</p>
            ) : (
              <div className="space-y-2">
                {entities.map((entity) => {
                  const isSelected = entity.id === selectedId
                  const isFollowed = entity.id === followId
                  const trackPointCount = entity.trackHistory?.length ?? 0
                  return (
                    <button
                      key={entity.id}
                      type="button"
                      onClick={() => {
                        setSelectedId(entity.id)
                        const coordinates = getEntityCoordinates(entity)
                        if (centerOnSelection && mapRef.current && coordinates) {
                          mapRef.current.panTo(coordinates)
                        }
                      }}
                      className={`w-full rounded-xl border px-3 py-3 text-left transition ${
                        isSelected
                          ? 'border-blue-500 bg-blue-950/40'
                          : 'border-gray-800 bg-gray-950/40 hover:border-gray-700 hover:bg-gray-900'
                      }`}
                    >
                      <div className="flex items-start justify-between gap-3">
                        <div>
                          <div className="font-medium text-white">{entity.label}</div>
                          <div className="text-xs text-gray-400">{entity.protocol ?? 'Unknown protocol'}</div>
                        </div>
                        <span
                          className="mt-0.5 inline-block h-3 w-3 rounded-full border border-white/20"
                          style={{ backgroundColor: entity.aliasColor ?? '#3b82f6' }}
                          aria-label="Track color"
                        />
                      </div>
                      <div className="mt-2 flex flex-wrap gap-2 text-[11px] text-gray-500">
                        <span>{trackPointCount} points</span>
                        <span>{formatTimestamp(entity.lastSeen)}</span>
                        {isFollowed && <span className="text-blue-300">Following</span>}
                        {!hasCoordinates(entity) && <span className="text-amber-300">Coordinates unavailable</span>}
                      </div>
                    </button>
                  )
                })}
              </div>
            )}
          </div>
        </section>

        <section className="grid min-h-0 gap-4 lg:grid-cols-[minmax(0,1fr),20rem]">
          <div className="min-h-120 overflow-hidden rounded-2xl border border-gray-800 bg-gray-900/80">
            <div ref={containerRef} className="h-full min-h-120 w-full" />
          </div>

          <aside className="flex min-h-0 flex-col rounded-2xl border border-gray-800 bg-gray-900/80 p-4">
            <h2 className="text-sm font-semibold uppercase tracking-wide text-gray-300">Selection</h2>

            {selectedEntity ? (
              <div className="mt-4 space-y-3 text-sm">
                <div>
                  <div className="text-xs uppercase tracking-wide text-gray-500">Label</div>
                  <div className="text-white">{selectedEntity.label}</div>
                </div>
                <div>
                  <div className="text-xs uppercase tracking-wide text-gray-500">Protocol</div>
                  <div className="text-white">{selectedEntity.protocol ?? 'Unknown'}</div>
                </div>
                <div>
                  <div className="text-xs uppercase tracking-wide text-gray-500">Coordinates</div>
                  {hasCoordinates(selectedEntity) ? (
                    <div className="text-white">
                      {selectedEntity.latitude.toFixed(5)}, {selectedEntity.longitude.toFixed(5)}
                    </div>
                  ) : (
                    <div className="text-amber-300">Unavailable</div>
                  )}
                </div>
                <div>
                  <div className="text-xs uppercase tracking-wide text-gray-500">Last Seen</div>
                  <div className="text-white">{formatTimestamp(selectedEntity.lastSeen)}</div>
                </div>
                <div>
                  <div className="text-xs uppercase tracking-wide text-gray-500">History</div>
                  <div className="text-white">{selectedEntity.trackHistory?.length ?? 0} recorded points</div>
                </div>
                {selectedEntity.aliasIcon && (
                  <div>
                    <div className="text-xs uppercase tracking-wide text-gray-500">Alias Icon</div>
                    <div className="text-white">{selectedEntity.aliasIcon}</div>
                  </div>
                )}
              </div>
            ) : (
              <p className="mt-4 text-sm text-gray-500">Select a tracked entity to inspect its live position and history.</p>
            )}
          </aside>
        </section>
      </div>

      {deleteConfirm && (
        <ConfirmationModal
          title={deleteConfirm.kind === 'all' ? 'Delete all tracks?' : 'Delete selected track?'}
          description={deleteConfirm.kind === 'all'
            ? `Delete all ${deleteConfirm.count} plotted tracks?`
            : `Delete track for ${deleteConfirm.label}?`}
          confirmLabel={deleteConfirm.kind === 'all' ? 'Delete all' : 'Delete'}
          confirmBusy={confirmBusy}
          errorMessage={confirmError}
          restoreFocusTo={deleteConfirm.trigger}
          onConfirm={handleConfirmDelete}
          onCancel={handleCancelConfirm}
        />
      )}
    </div>
  )
}