import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute } from '@angular/router';

declare global {
  interface Window {
    dataLayer?: Record<string, unknown>[];
  }
}

const WHATSAPP_URL_PADRAO =
  'https://api.whatsapp.com/send/?phone=556182767109&text&type=phone_number&app_absent=0';

@Component({
  selector: 'app-whatsapp-redirect',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="min-h-[70vh] flex items-center justify-center bg-slate-50 px-4 py-12 font-sans">
      <div class="max-w-md w-full bg-white rounded-3xl border border-slate-200 shadow-sm p-8 text-center space-y-5">
        <div class="w-16 h-16 mx-auto rounded-2xl bg-[#25D366]/15 text-[#25D366] flex items-center justify-center">
          <svg class="w-9 h-9" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
            <path d="M12.031 2C6.504 2 2.01 6.494 2.01 12.021c0 1.766.461 3.49 1.337 5.008L2 22l5.107-1.339a9.974 9.974 0 0 0 4.924 1.298h.004c5.526 0 10.02-4.494 10.02-10.021C22.055 6.494 17.558 2 12.031 2zm5.839 14.222c-.246.691-1.434 1.32-1.979 1.402-.507.076-1.15.108-1.855-.117-.428-.136-.978-.318-1.685-.623-2.966-1.281-4.902-4.274-5.05-4.472-.148-.197-1.206-1.605-1.206-3.062 0-1.457.763-2.174 1.034-2.471.271-.296.591-.37.788-.37.197 0 .394.002.567.01.182.009.426-.069.666.508.246.592.838 2.048.912 2.196.074.148.123.321.025.518-.099.197-.148.321-.296.493-.148.173-.311.386-.444.518-.148.148-.302.309-.13.605.173.296.767 1.265 1.646 2.049 1.131 1.009 2.084 1.322 2.38 1.47.296.148.469.123.641-.074.173-.197.739-.863.937-1.159.197-.296.394-.247.666-.148.271.099 1.726.814 2.022.962.296.148.493.222.567.345.074.123.074.715-.172 1.406z" />
          </svg>
        </div>

        <div class="space-y-1.5">
          <h1 class="text-xl font-extrabold text-slate-900">
            Abrindo o WhatsApp...
          </h1>
          <p class="text-xs sm:text-sm text-slate-500">
            Você está sendo redirecionado para o nosso atendimento oficial no WhatsApp.
          </p>
        </div>

        <a
          [href]="whatsappUrl"
          class="inline-flex items-center justify-center gap-2 w-full py-3 px-5 rounded-xl bg-[#25D366] hover:bg-[#1EBE5D] text-white font-bold text-sm shadow-sm transition-colors">
          <span>Continuar para o WhatsApp</span>
          <span>→</span>
        </a>
      </div>
    </div>
  `
})
export class WhatsappRedirectComponent implements OnInit {
  private route = inject(ActivatedRoute);

  whatsappUrl = WHATSAPP_URL_PADRAO;

  ngOnInit(): void {
    const texto = this.route.snapshot.queryParamMap.get('text')?.trim();
    if (texto) {
      this.whatsappUrl = `https://api.whatsapp.com/send/?phone=556182767109&text=${encodeURIComponent(texto)}&type=phone_number&app_absent=0`;
    }

    if (typeof window !== 'undefined') {
      window.dataLayer = window.dataLayer || [];
      window.dataLayer.push({
        event: 'whatsapp_redirect',
        whatsapp_phone: '556182767109'
      });

      setTimeout(() => {
        window.location.replace(this.whatsappUrl);
      }, 350);
    }
  }
}
