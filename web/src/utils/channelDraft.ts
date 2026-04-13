import type { ChannelDTO, ChannelRequest, TunerDTO } from '../api/client'
import { deepEqual } from './deepEqual'

export interface ChannelDraft {
  name: string
  system: string
  site: string
  aliasListName: string
  frequencyListText: string
  decoderType: string
  decoderConfig: Record<string, unknown>
  auxiliaryDecoders: string[]
  recordingTypes: string[]
  eventLogTypes: string[]
  autoStart: boolean
  preferredTuner: string
  preferredFrequencyHz: string
  frequencyRotationDelayMs: string
  autoStartOrder: string
}

interface BuildChannelRequestOptions {
  nameRequiredMessage?: string
}

function formatFrequencyListInput(frequencies: number[] | undefined): string {
  return (frequencies ?? []).join('\n')
}

function normalizeFrequencyListDraftText(value: string): string {
  return value
    .split(/[\s,]+/)
    .map(token => token.trim())
    .filter(Boolean)
    .join(',')
}

function formatOptionalNumberInput(value: number | null | undefined): string {
  return value == null ? '' : String(value)
}

function arraysEqual(left: string[] | undefined, right: string[] | undefined): boolean {
  const leftValues = left ?? []
  const rightValues = right ?? []

  if (leftValues.length !== rightValues.length) {
    return false
  }

  const sortedLeft = [...leftValues].sort()
  const sortedRight = [...rightValues].sort()

  for (let index = 0; index < sortedLeft.length; index += 1) {
    if (sortedLeft[index] !== sortedRight[index]) {
      return false
    }
  }

  return true
}

function configsEqual(left: Record<string, unknown> | undefined, right: Record<string, unknown> | undefined): boolean {
  return deepEqual(left, right)
}

function parseFrequencyListInput(value: string): { values?: number[]; error?: string } {
  const tokens = value
    .split(/[\s,]+/)
    .map(token => token.trim())
    .filter(Boolean)

  if (tokens.length === 0) {
    return { error: 'At least one frequency is required.' }
  }

  const values: number[] = []

  for (const token of tokens) {
    if (!/^\d+$/.test(token)) {
      return { error: `Frequency "${token}" must be a positive integer in Hz.` }
    }

    const parsed = Number.parseInt(token, 10)
    if (!Number.isFinite(parsed) || parsed <= 0) {
      return { error: `Frequency "${token}" must be a positive integer in Hz.` }
    }

    values.push(parsed)
  }

  return { values }
}

function parseOptionalPositiveInteger(value: string, label: string): { value?: number; error?: string } {
  const trimmed = value.trim()

  if (!trimmed) {
    return {}
  }

  if (!/^\d+$/.test(trimmed)) {
    return { error: `${label} must be a positive integer.` }
  }

  const parsed = Number.parseInt(trimmed, 10)
  if (!Number.isFinite(parsed) || parsed <= 0) {
    return { error: `${label} must be a positive integer.` }
  }

  return { value: parsed }
}

function parseAutoStartOrderInput(value: string): { value?: number; clear: boolean; error?: string } {
  const trimmed = value.trim()

  if (!trimmed) {
    return { clear: true }
  }

  if (!/^\d+$/.test(trimmed)) {
    return { clear: false, error: 'Auto-start order must be a positive integer.' }
  }

  const parsed = Number.parseInt(trimmed, 10)
  if (!Number.isFinite(parsed) || parsed <= 0) {
    return { clear: false, error: 'Auto-start order must be a positive integer.' }
  }

  return { value: parsed, clear: false }
}

export function createEmptyChannelDraft(): ChannelDraft {
  return {
    name: '',
    system: '',
    site: '',
    aliasListName: '',
    frequencyListText: '',
    decoderType: '',
    decoderConfig: {},
    auxiliaryDecoders: [],
    recordingTypes: [],
    eventLogTypes: [],
    autoStart: false,
    preferredTuner: '',
    preferredFrequencyHz: '',
    frequencyRotationDelayMs: '',
    autoStartOrder: '',
  }
}

export function createChannelDraft(channel: ChannelDTO): ChannelDraft {
  return {
    name: channel.name ?? '',
    system: channel.system ?? '',
    site: channel.site ?? '',
    aliasListName: channel.aliasListName ?? '',
    frequencyListText: formatFrequencyListInput(channel.frequencyList),
    decoderType: channel.decoderType ?? '',
    decoderConfig: { ...(channel.decoderConfig ?? {}) },
    auxiliaryDecoders: [...(channel.auxiliaryDecoders ?? [])],
    recordingTypes: [...(channel.recordingTypes ?? [])],
    eventLogTypes: [...(channel.eventLogTypes ?? [])],
    autoStart: channel.autoStart ?? false,
    preferredTuner: channel.preferredTuner ?? '',
    preferredFrequencyHz: formatOptionalNumberInput(channel.preferredFrequencyHz),
    frequencyRotationDelayMs: formatOptionalNumberInput(channel.frequencyRotationDelayMs),
    autoStartOrder: formatOptionalNumberInput(channel.autoStartOrder),
  }
}

export function buildChannelRequestFromDraft(
  draft: ChannelDraft,
  options: BuildChannelRequestOptions = {},
): { request?: ChannelRequest; error?: string } {
  const name = draft.name.trim()
  if (!name) {
    return { error: options.nameRequiredMessage ?? 'Channel name is required.' }
  }

  const decoderType = draft.decoderType.trim()
  if (!decoderType) {
    return { error: 'Decoder type is required.' }
  }

  const frequencyList = parseFrequencyListInput(draft.frequencyListText)
  if (frequencyList.error || !frequencyList.values || frequencyList.values.length === 0) {
    return { error: frequencyList.error ?? 'At least one frequency is required.' }
  }

  const preferredFrequencyHz = parseOptionalPositiveInteger(draft.preferredFrequencyHz, 'Preferred frequency')
  if (preferredFrequencyHz.error) {
    return { error: preferredFrequencyHz.error }
  }

  const frequencyRotationDelayMs = parseOptionalPositiveInteger(draft.frequencyRotationDelayMs, 'Frequency rotation delay')
  if (frequencyRotationDelayMs.error) {
    return { error: frequencyRotationDelayMs.error }
  }

  const autoStartOrder = parseAutoStartOrderInput(draft.autoStartOrder)
  if (autoStartOrder.error) {
    return { error: autoStartOrder.error }
  }

  return {
    request: {
      name,
      system: draft.system.trim(),
      site: draft.site.trim(),
      aliasListName: draft.aliasListName.trim(),
      frequencyHz: frequencyList.values[0],
      frequencyList: frequencyList.values,
      decoderType,
      decoderConfig: draft.decoderConfig,
      auxiliaryDecoders: draft.auxiliaryDecoders,
      recordingTypes: draft.recordingTypes,
      eventLogTypes: draft.eventLogTypes,
      autoStart: draft.autoStart,
      preferredTuner: draft.preferredTuner.trim(),
      preferredFrequencyHz: preferredFrequencyHz.value,
      frequencyRotationDelayMs: frequencyRotationDelayMs.value,
      autoStartOrder: autoStartOrder.clear ? 0 : autoStartOrder.value,
    },
  }
}

export function compareChannelDraftToChannel(draft: ChannelDraft, channel: ChannelDTO): boolean {
  return (
    draft.name === (channel.name ?? '')
    && draft.system === (channel.system ?? '')
    && draft.site === (channel.site ?? '')
    && draft.aliasListName === (channel.aliasListName ?? '')
    && normalizeFrequencyListDraftText(draft.frequencyListText) === normalizeFrequencyListDraftText(formatFrequencyListInput(channel.frequencyList))
    && draft.decoderType === (channel.decoderType ?? '')
    && configsEqual(draft.decoderConfig, channel.decoderConfig ?? undefined)
    && arraysEqual(draft.auxiliaryDecoders, channel.auxiliaryDecoders)
    && arraysEqual(draft.recordingTypes, channel.recordingTypes)
    && arraysEqual(draft.eventLogTypes, channel.eventLogTypes)
    && draft.autoStart === (channel.autoStart ?? false)
    && draft.preferredTuner.trim() === (channel.preferredTuner ?? '')
    && draft.preferredFrequencyHz.trim() === formatOptionalNumberInput(channel.preferredFrequencyHz)
    && draft.frequencyRotationDelayMs.trim() === formatOptionalNumberInput(channel.frequencyRotationDelayMs)
    && draft.autoStartOrder.trim() === formatOptionalNumberInput(channel.autoStartOrder)
  )
}

export function deriveTunerNames(tuners: TunerDTO[]): string[] {
  return Array.from(new Set(tuners.map(tuner => tuner.name).filter(name => name.trim().length > 0)))
    .sort((left, right) => left.localeCompare(right))
}
