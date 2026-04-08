import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const activateMock = vi.fn()
const deactivateMock = vi.fn().mockResolvedValue(undefined)
const clientFactory = vi.fn((config: Record<string, unknown>) => ({
  ...config,
  connectHeaders: {},
  activate: activateMock,
  deactivate: deactivateMock,
}))

vi.mock('@stomp/stompjs', () => ({
  Client: class MockClient {
    constructor(config: Record<string, unknown>) {
      return clientFactory(config)
    }
  },
}))

vi.mock('sockjs-client', () => ({
  default: vi.fn(() => ({ readyState: 1 })),
}))

describe('useStompStore', () => {
  beforeEach(() => {
    vi.resetModules()
    activateMock.mockReset()
    deactivateMock.mockReset()
    deactivateMock.mockResolvedValue(undefined)
    clientFactory.mockClear()
  })

  afterEach(async () => {
    const { useAuthStore } = await import('./authStore')
    const { useStompStore } = await import('./stompStore')

    useAuthStore.getState().logout()
    await useStompStore.getState().disconnectAsync()
  })

  it('configures 10-second heartbeats and forwards the bearer token into connect headers', async () => {
    const { useAuthStore } = await import('./authStore')
    useAuthStore.getState().setAccessToken('token-123', 60, 'tester')

    const { STOMP_HEARTBEAT_MS, useStompStore } = await import('./stompStore')
    useStompStore.getState().connect()

    expect(clientFactory).toHaveBeenCalledTimes(1)

    const client = useStompStore.getState().client as unknown as {
      heartbeatIncoming: number
      heartbeatOutgoing: number
      connectHeaders: Record<string, string>
      beforeConnect: (client: unknown) => Promise<void>
    }

    expect(client.heartbeatIncoming).toBe(STOMP_HEARTBEAT_MS)
    expect(client.heartbeatOutgoing).toBe(STOMP_HEARTBEAT_MS)

    await client.beforeConnect(client)

    expect(client.connectHeaders).toEqual({ Authorization: 'Bearer token-123' })
    expect(activateMock).toHaveBeenCalledTimes(1)
  })

  it('awaits client deactivation through disconnectAsync', async () => {
    const { useStompStore } = await import('./stompStore')

    useStompStore.getState().connect()
    await useStompStore.getState().disconnectAsync()

    expect(deactivateMock).toHaveBeenCalledTimes(1)
    expect(useStompStore.getState().client).toBeNull()
    expect(useStompStore.getState().connected).toBe(false)
    expect(useStompStore.getState().connecting).toBe(false)
  })
})