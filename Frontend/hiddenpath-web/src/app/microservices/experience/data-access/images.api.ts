import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { serviceUrl } from '@core/http/gateway';
import { ExperienceImage, ExperienceImageRequest } from './models';

@Injectable({ providedIn: 'root' })
export class ExperienceImagesApi {
  private readonly http = inject(HttpClient);
  private readonly root = `${serviceUrl('experience-service')}/experiences`;

  private url(experienceId: string): string {
    return `${this.root}/${experienceId}/images`;
  }

  list(experienceId: string): Observable<ExperienceImage[]> {
    return this.http.get<ExperienceImage[]>(this.url(experienceId));
  }

  create(experienceId: string, body: ExperienceImageRequest): Observable<ExperienceImage> {
    return this.http.post<ExperienceImage>(this.url(experienceId), body);
  }

  /** Photo sent as multipart/form-data (field "file"): lighter than a base64 JSON body. */
  upload(experienceId: string, photo: Blob, cover: boolean): Observable<ExperienceImage> {
    const form = new FormData();
    form.append('file', photo, photo instanceof File ? photo.name : 'photo.jpg');
    return this.http.post<ExperienceImage>(`${this.url(experienceId)}/upload`, form, {
      params: { cover: String(cover) },
    });
  }

  update(experienceId: string, imageId: string, body: ExperienceImageRequest): Observable<ExperienceImage> {
    return this.http.put<ExperienceImage>(`${this.url(experienceId)}/${imageId}`, body);
  }

  delete(experienceId: string, imageId: string): Observable<void> {
    return this.http.delete<void>(`${this.url(experienceId)}/${imageId}`);
  }
}