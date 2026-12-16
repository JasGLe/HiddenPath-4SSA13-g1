import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { serviceUrl } from '@core/http/gateway';
import { Category } from './models';

@Injectable({ providedIn: 'root' })
export class CategoriesApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${serviceUrl('experience-service')}/categories`;

  list(): Observable<Category[]> {
    return this.http.get<Category[]>(this.base);
  }

  create(name: string): Observable<Category> {
    return this.http.post<Category>(this.base, { name });
  }

  update(id: string, name: string): Observable<Category> {
    return this.http.put<Category>(`${this.base}/${id}`, { name });
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}`);
  }
}