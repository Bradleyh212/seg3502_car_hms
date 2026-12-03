import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import type {
  Certification, Hike, HikeFilters, HikeMap, HikerEntry, SchedulerRun, TrailRefresh, MemberHike, Membership, NewAccount, NewHike,
  OrganizerOption, Profile, ProfileDetails, Registration, Signup, Trail, TrailUsage,
} from './models';

@Injectable({ providedIn: 'root' })
export class Transport {
  private readonly http = inject(HttpClient);
  private csrfRequest?: Promise<void>;

  get<T>(path: string, params?: Record<string, string>): Promise<T> {
    return firstValueFrom(this.http.get<T>(`/api${path}`, { params }));
  }

  csrf(): Promise<void> {
    return this.csrfRequest ??= this.get<void>('/auth/csrf').finally(() => this.csrfRequest = undefined);
  }

  async write<T>(method: 'POST' | 'PUT' | 'DELETE', path: string, body?: unknown): Promise<T> {
    // Spring may rotate the token on authentication and another tab may have signed out.
    await this.csrf();
    return firstValueFrom(this.http.request<T>(method, `/api${path}`, { body }));
  }
}

@Injectable({ providedIn: 'root' })
export class CairnApi {
  private readonly api = inject(Transport);

  openHikes(filters: HikeFilters) {
    const params: Record<string, string> = {};
    if (filters.trail.trim()) params['trail'] = filters.trail.trim();
    if (filters.date) params['date'] = filters.date;
    if (filters.difficulty) params['difficulty'] = filters.difficulty;
    return this.api.get<Hike[]>('/hikes', params);
  }

  availableHikes() { return this.api.get<MemberHike[]>('/hikes/available'); }
  hike(id: string) { return this.api.get<MemberHike>(`/hikes/${encodeURIComponent(id)}`); }
  register(body: NewAccount) { return this.api.write<void>('POST', '/hikers', body); }
  signUp(id: string) { return this.api.write<Signup>('POST', `/hikes/${encodeURIComponent(id)}/registration`); }
  cancelSignup(id: string) { return this.api.write<void>('DELETE', `/hikes/${encodeURIComponent(id)}/registration`); }
  registrations() { return this.api.get<Registration[]>('/me/registrations'); }
  profile() { return this.api.get<Profile>('/me/profile'); }
  saveProfile(body: ProfileDetails) { return this.api.write<void>('PUT', '/me/profile', body); }
  managedHikes() { return this.api.get<MemberHike[]>('/manage/hikes'); }
  createHike(body: NewHike) { return this.api.write<{ hikeId: string }>('POST', '/hikes', body); }
  cancelHike(id: string, reason: string) {
    return this.api.write<void>('POST', `/hikes/${encodeURIComponent(id)}/cancellation`, { reason });
  }
  eligibleTrails(date: string) { return this.api.get<Trail[]>('/manage/trails', { date }); }
  eligibleOrganizers(trailId: string, date: string) {
    return this.api.get<OrganizerOption[]>('/manage/organizers', { trailId, date });
  }
  hikers() { return this.api.get<HikerEntry[]>('/admin/hikers'); }
  hiker(email: string) { return this.api.get<Profile>(`/admin/hikers/${encodeURIComponent(email)}`); }
  membership(email: string, membershipStatus: Membership) {
    return this.api.write<void>('PUT', `/admin/hikers/${encodeURIComponent(email)}/membership`, { membershipStatus });
  }
  certify(email: string, certification: Certification) {
    return this.api.write<void>('PUT', `/admin/hikers/${encodeURIComponent(email)}/certification`, certification);
  }
  hikeMap(id: string) { return this.api.get<HikeMap>(`/hikes/${encodeURIComponent(id)}/map`); }
  trailMap(id: string) { return this.api.get<HikeMap>(`/manage/trails/${encodeURIComponent(id)}/geometry`); }
  refreshTrails() { return this.api.write<TrailRefresh>('POST', '/admin/trails/refresh'); }
  demoAvailable() { return this.api.get<void>('/admin/demo/scheduler'); }
  demoPrepare() { return this.api.write<{ closing: string; reminder: string }>('POST', '/admin/demo/scheduler/fixtures'); }
  demoClose() { return this.api.write<SchedulerRun>('POST', '/admin/demo/scheduler/close'); }
  demoRemind(outage: boolean) {
    return this.api.write<SchedulerRun>('POST', `/admin/demo/scheduler/remind?outage=${outage}`);
  }
  reportTrails() { return this.api.get<Trail[]>('/admin/trails'); }
  report(trailId: string, from: string, to: string) {
    return this.api.get<TrailUsage>('/admin/trail-usage', { trailId, from, to });
  }
}
