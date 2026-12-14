import { Injectable, computed, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, tap } from 'rxjs';
import { AuthResponse, Role, Usuario } from '../models';

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  private readonly apiUrl = (typeof window !== 'undefined' && window.location.hostname !== 'localhost' && window.location.hostname !== '127.0.0.1')
    ? '/api/v1/auth'
    : 'http://localhost:8080/api/v1/auth';

  private readonly TOKEN_KEY = 'estetica_jwt_token';
  private readonly USER_KEY = 'estetica_user_data';

  // Signals para estado reativo
  currentUser = signal<Usuario | null>(this.getStoredUser());
  token = signal<string | null>(this.getStoredToken());

  isAuthenticated = computed(() => {
    const tk = this.token();
    return !!tk && !this.isJwtExpired(tk) && !!this.currentUser();
  });
  isAdmin = computed(() => this.currentUser()?.role === 'ROLE_ADMIN');
  isProfissional = computed(() => this.currentUser()?.role === 'ROLE_PROFISSIONAL');
  isAdminOrProfissional = computed(() => this.isAdmin() || this.isProfissional());

  constructor(private http: HttpClient) {}

  obterSlugAtual(): string {
    if (typeof window === 'undefined') return 'agendoou';
    const params = new URLSearchParams(window.location.search);
    const param = params.get('empresa') || params.get('loja') || params.get('tenant');
    if (param) return param.trim().toLowerCase();

    const hostname = window.location.hostname.toLowerCase();
    for (const dominioBase of ['agendoousistemas.com.br', 'logistadigital.com.br']) {
      if (hostname.endsWith(`.${dominioBase}`)) {
        const sub = hostname.replace(`.${dominioBase}`, '').trim();
        if (sub && !['www', 'api', 'app', 'painel'].includes(sub)) {
          return sub;
        }
      }
    }
    return 'agendoou';
  }

  login(dados: { login: string; senha: string; host?: string; origin?: string; slug?: string }): Observable<AuthResponse> {
    const slugAtual = dados.slug || this.obterSlugAtual();
    const payload = {
      ...dados,
      slug: slugAtual,
      host: dados.host || (typeof window !== 'undefined' ? window.location.host : ''),
      origin: dados.origin || (typeof window !== 'undefined' ? window.location.origin : '')
    };
    return this.http.post<AuthResponse>(`${this.apiUrl}/login`, payload).pipe(
      tap(res => this.handleAuthSuccess(res))
    );
  }

  alterarSenha(novaSenha: string): Observable<{ message: string }> {
    return this.http.put<{ message: string }>(`${this.apiUrl}/alterar-senha`, { novaSenha });
  }

  esqueciSenha(identificador: string): Observable<{ message: string; canalEnvio: string }> {
    return this.http.post<{ message: string; canalEnvio: string }>(`${this.apiUrl}/esqueci-senha`, {
      identificador,
      slug: this.obterSlugAtual(),
      host: typeof window !== 'undefined' ? window.location.host : '',
      origin: typeof window !== 'undefined' ? window.location.origin : ''
    });
  }

  redefinirSenha(identificador: string, codigo: string, novaSenha: string): Observable<{ message: string }> {
    return this.http.post<{ message: string }>(`${this.apiUrl}/redefinir-senha`, {
      identificador,
      codigo,
      novaSenha,
      slug: this.obterSlugAtual(),
      host: typeof window !== 'undefined' ? window.location.host : '',
      origin: typeof window !== 'undefined' ? window.location.origin : ''
    });
  }

  primeiroAcesso(dados: { telefoneWhatsApp: string; novaSenha: string }): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(`${this.apiUrl}/primeiro-acesso`, dados).pipe(
      tap(res => this.handleAuthSuccess(res))
    );
  }

  verificarPrimeiroAcesso(telefone: string): Observable<{ existe: boolean; nome: string; primeiroAcesso: boolean }> {
    return this.http.get<{ existe: boolean; nome: string; primeiroAcesso: boolean }>(`${this.apiUrl}/verificar-primeiro-acesso?telefone=${encodeURIComponent(telefone)}`);
  }

  registrar(dados: { nome: string; email?: string; telefoneWhatsApp: string; senha: string; slug?: string; host?: string }): Observable<AuthResponse> {
    const slugAtual = dados.slug || this.obterSlugAtual();
    const payload = {
      ...dados,
      slug: slugAtual,
      host: dados.host || (typeof window !== 'undefined' ? window.location.host : '')
    };
    return this.http.post<AuthResponse>(`${this.apiUrl}/registrar`, payload).pipe(
      tap(res => this.handleAuthSuccess(res))
    );
  }

  logout(): void {
    localStorage.removeItem(this.TOKEN_KEY);
    localStorage.removeItem(this.USER_KEY);
    this.token.set(null);
    this.currentUser.set(null);
  }

  salvarSessaoDireta(token: string, usuario?: Usuario | null, tenantSlug?: string, nomeEmpresa?: string, logoUrl?: string): void {
    const user: Usuario = usuario
      ? {
          ...usuario,
          ativo: true,
          tenantSlug: usuario.tenantSlug ?? tenantSlug,
          nomeEmpresa: usuario.nomeEmpresa ?? nomeEmpresa,
          logoUrl: usuario.logoUrl ?? logoUrl
        }
      : {
          id: 0,
          nome: nomeEmpresa || 'Administrador',
          email: '',
          telefoneWhatsApp: '',
          role: 'ROLE_ADMIN',
          ativo: true,
          tenantSlug,
          nomeEmpresa,
          logoUrl
        };
    localStorage.setItem(this.TOKEN_KEY, token);
    localStorage.setItem(this.USER_KEY, JSON.stringify(user));
    this.token.set(token);
    this.currentUser.set(user);
  }

  private handleAuthSuccess(res: AuthResponse): void {
    const user: Usuario = {
      id: res.id,
      nome: res.nome,
      email: res.email,
      telefoneWhatsApp: res.telefoneWhatsApp,
      role: res.role,
      ativo: true,
      tenantSlug: res.tenantSlug,
      nomeEmpresa: res.nomeEmpresa,
      logoUrl: res.logoUrl
    };
    localStorage.setItem(this.TOKEN_KEY, res.token);
    localStorage.setItem(this.USER_KEY, JSON.stringify(user));
    this.token.set(res.token);
    this.currentUser.set(user);
  }

  private getStoredToken(): string | null {
    const tk = localStorage.getItem(this.TOKEN_KEY);
    if (tk && this.isJwtExpired(tk)) {
      localStorage.removeItem(this.TOKEN_KEY);
      localStorage.removeItem(this.USER_KEY);
      return null;
    }
    return tk;
  }

  private getStoredUser(): Usuario | null {
    const tk = localStorage.getItem(this.TOKEN_KEY);
    if (!tk || this.isJwtExpired(tk)) {
      return null;
    }
    const data = localStorage.getItem(this.USER_KEY);
    if (!data) return null;
    try {
      return JSON.parse(data) as Usuario;
    } catch {
      return null;
    }
  }

  isJwtExpired(token: string | null): boolean {
    if (!token) return true;
    try {
      const parts = token.split('.');
      if (parts.length !== 3) return true;
      const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
      const payload = JSON.parse(atob(base64));
      if (!payload || typeof payload.exp !== 'number') return false;
      return payload.exp * 1000 <= Date.now();
    } catch {
      return true;
    }
  }
}

