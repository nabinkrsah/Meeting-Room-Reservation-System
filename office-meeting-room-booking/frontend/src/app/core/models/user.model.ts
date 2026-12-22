export type UserRole = 'EMPLOYEE' | 'OFFICE_ADMIN';

export interface UserProfile {
  email: string;
  name: string;
  role: UserRole;
}

export interface LoginResponse {
  accessToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: UserProfile;
}
