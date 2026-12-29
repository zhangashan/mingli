/** 联系作者微信二维码：按 docs/api-contract.md 7.4 真实接口实现。 */
import { request } from './http'

export const CONTACT_QR_ENDPOINTS = {
  contactQr: '/admin/site-config/contact-qr',
} as const

export interface ContactQr {
  /** 二维码图片地址；未上传时为 null */
  url: string | null
  updatedAt: string | null
}

export const QR_ALLOWED_TYPES = ['image/png', 'image/jpeg', 'image/webp']
export const QR_MAX_BYTES = 2 * 1024 * 1024

export const contactQrApi = {
  get: (): Promise<ContactQr> =>
    request<ContactQr>({ method: 'GET', url: CONTACT_QR_ENDPOINTS.contactQr }),
  upload: (file: File): Promise<ContactQr> => {
    const form = new FormData()
    form.append('file', file)
    return request<ContactQr>({ method: 'POST', url: CONTACT_QR_ENDPOINTS.contactQr, data: form, headers: { 'Content-Type': 'multipart/form-data' } })
  },
  remove: (): Promise<ContactQr> =>
    request<ContactQr>({ method: 'DELETE', url: CONTACT_QR_ENDPOINTS.contactQr }),
}
