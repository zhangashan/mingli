export type LegalKey = 'terms' | 'privacy' | 'disclaimer'

export const LEGAL_LINKS: { key: LegalKey; title: string; to: string }[] = [
  { key: 'terms', title: '用户协议', to: '/terms' },
  { key: 'privacy', title: '隐私政策', to: '/privacy' },
  { key: 'disclaimer', title: '免责声明', to: '/disclaimer' },
]

export const RESULT_DISCLAIMER = '本内容仅供传统历法与古籍学理研习，不构成医疗、法律、投资、婚恋等任何决策建议。'
