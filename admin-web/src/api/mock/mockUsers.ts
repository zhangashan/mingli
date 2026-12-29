/** mock 用户样本，供次数、邀请、礼品码兑换记录共用。 */
export interface MockUserBrief {
  userId: number
  username: string
  nickname: string
}

export const MOCK_USERS: MockUserBrief[] = Array.from({ length: 24 }, (_, i) => ({
  userId: i + 1,
  username: i === 0 ? 'admin' : 'user' + String(i + 1).padStart(3, '0'),
  nickname: i === 0 ? '管理员' : ['青云', '听雨', '南山', '知微', '观澜', '松风', '明月'][i % 7] + (i + 1),
}))

export function mockUser(id: number): MockUserBrief {
  return MOCK_USERS.find((u) => u.userId === id) ?? { userId: id, username: 'user' + id, nickname: '用户' + id }
}
