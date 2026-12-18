import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import type { EventOption, StatisticsFilter, StatisticsReport } from '../models/statistics.model';

@Injectable({providedIn: 'root'})
export class StatisticsService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1/admin/estadisticas';
  options() { return this.http.get<EventOption[]>(this.base + '/opciones'); }
  report(filter: StatisticsFilter) {
    let params = new HttpParams();
    for (const [key, value] of Object.entries(filter)) if (value) params = params.set(key,value);
    return this.http.get<StatisticsReport>(this.base,{params});
  }
}
