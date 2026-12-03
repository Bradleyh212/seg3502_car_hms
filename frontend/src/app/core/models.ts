export type Role = 'HIKER' | 'ORGANIZER' | 'ADMINISTRATOR';
export type Difficulty = 'EASY' | 'MODERATE' | 'DIFFICULT' | 'VERY_DIFFICULT';
export type Skill = 'BEGINNER' | 'INTERMEDIATE' | 'ADVANCED' | 'EXPERT';
export type Membership = 'ACTIVE' | 'EXPIRED' | 'SUSPENDED';
export type RegistrationStatus = 'CONFIRMED' | 'WAITLISTED' | 'CANCELLED';
export type HikeState = 'OPEN' | 'FULL' | 'CLOSED' | 'CANCELLED';

export interface SessionAccount { email: string; roles: Role[] }
export interface Trail {
  trailId: string;
  name: string;
  difficulty: Difficulty | null;
  startLocation: string;
  publishedSeason?: string | null;
  surface?: string | null;
  sector?: string | null;
  zone?: string | null;
  parkingAvailable?: boolean | null;
}
export interface Hike {
  hikeId: string;
  title: string;
  description: string;
  trail: Trail;
  organizerName: string;
  startsAt: string;
  expectedDuration: string;
  registrationDeadline: string;
  capacity: number;
  remainingPlaces: number;
}
export interface MemberHike extends Hike {
  state: HikeState;
  myRegistration: RegistrationStatus | null;
  canRegister: boolean;
  canCancel: boolean;
}
export interface HikeFilters { trail: string; date: string; difficulty: '' | Difficulty }
export interface Signup { status: 'CONFIRMED' | 'WAITLISTED'; waitlistPosition: number | null }
export interface Registration {
  hikeId: string;
  hikeTitle: string;
  trailName: string;
  startsAt: string;
  registrationDeadline: string;
  registeredAt: string;
  status: RegistrationStatus;
  canCancel: boolean;
}
export interface ProfileDetails {
  name: string;
  phoneNumber: string;
  homeAddress: string;
  dateOfBirth: string;
  emergencyContact: { name: string; phoneNumber: string };
  skillLevel: Skill;
}
export interface Certification {
  certificateNumber: string;
  issuedOn: string;
  expiresOn: string;
  organizerLevel: Difficulty;
}
export interface Profile {
  email: string;
  details: ProfileDetails;
  membershipStatus: Membership;
  organizerCertification: Certification | null;
}
export interface NewAccount {
  email: string;
  password: string;
  invitationCode: string;
  liabilityWaiverAccepted: boolean;
  legalGuardianName: string | null;
  details: ProfileDetails;
}
export interface GeoPoint { latitude: number; longitude: number }
export interface TrailGeography { lines: GeoPoint[][] }
export interface HikeMap { geography: TrailGeography | null; meetingPoint: GeoPoint | null }
export interface SchedulerRun { processed: number; failed: number }
export interface TrailRefresh { count: number; updated: boolean; lastSuccessAt: string | null }

export interface NewHike {
  title: string;
  description: string;
  trailId: string;
  meetingPoint?: GeoPoint;
  startsAt: string;
  expectedDuration: string;
  registrationDeadline: string;
  capacity: number;
}
export interface HikerEntry { email: string; name: string; membershipStatus: Membership; organizer: boolean }
export interface OrganizerOption { name: string; level: Difficulty }
export interface TrailUsage {
  trail: Trail;
  from: string;
  to: string;
  hikes: number;
  participants: number;
  cancelledHikes: number;
}

export const difficulties: Record<Difficulty, string> = {
  EASY: 'Facile', MODERATE: 'Modérée', DIFFICULT: 'Difficile', VERY_DIFFICULT: 'Très difficile',
};
export const skills: Record<Skill, string> = {
  BEGINNER: 'Débutant', INTERMEDIATE: 'Intermédiaire', ADVANCED: 'Avancé', EXPERT: 'Expert',
};
export const memberships: Record<Membership, string> = {
  ACTIVE: 'Active', EXPIRED: 'Expirée', SUSPENDED: 'Suspendue',
};
export const registrationLabels: Record<RegistrationStatus, string> = {
  CONFIRMED: 'Confirmée', WAITLISTED: 'Liste d’attente', CANCELLED: 'Annulée',
};
export const hikeStates: Record<HikeState, string> = {
  OPEN: 'Ouverte', FULL: 'Complète', CLOSED: 'Fermée', CANCELLED: 'Annulée',
};
