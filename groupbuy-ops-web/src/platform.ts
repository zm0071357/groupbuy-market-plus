export const isInternalPlatform = document.documentElement.dataset.platform === 'internal'
export const platformName = isInternalPlatform ? '内部平台' : '开放平台'
