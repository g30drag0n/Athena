import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import { GraphResponse, ProjectResponse, UploadResponse } from './models';

const API_BASE = environment.apiBaseUrl;

@Injectable({ providedIn: 'root' })
export class ProjectService {
  constructor(private http: HttpClient) {}

  upload(name: string, files: File[]): Observable<UploadResponse> {
    const form = new FormData();
    form.append('name', name);
    for (const file of files) {
      form.append('files', file);
    }
    return this.http.post<UploadResponse>(`${API_BASE}/projects`, form);
  }

  getProject(id: string): Observable<ProjectResponse> {
    return this.http.get<ProjectResponse>(`${API_BASE}/projects/${id}`);
  }

  getGraph(id: string): Observable<GraphResponse> {
    return this.http.get<GraphResponse>(`${API_BASE}/projects/${id}/graph`);
  }

  cypherDownloadUrl(id: string): string {
    return `${API_BASE}/projects/${id}/cypher`;
  }
}
