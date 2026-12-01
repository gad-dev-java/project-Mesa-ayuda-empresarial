import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';

export interface Category {
  id: string;
  name: string;
  active: boolean;
}

@Injectable({ providedIn: 'root' })
export class CategoryApiService {
  private readonly http = inject(HttpClient);
  private readonly url = 'http://localhost:8080/api/v1/categories';

  list(includeInactive = false) {
    return this.http.get<Category[]>(this.url, {
      params: includeInactive ? { includeInactive: 'true' } : {},
    });
  }

  create(name: string) {
    return this.http.post<Category>(this.url, { name });
  }

  setActive(id: string, active: boolean) {
    return this.http.patch<Category>(`${this.url}/${id}`, { active });
  }
}
