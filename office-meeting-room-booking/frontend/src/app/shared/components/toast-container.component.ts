import { CommonModule } from '@angular/common';
import { Component, inject } from '@angular/core';
import { ToastService } from '../../core/services/toast.service';

@Component({
  selector: 'app-toast-container',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="toast-stack" role="status" aria-live="polite">
      @for (toast of toastService.toasts(); track toast.id) {
        <div class="toast" [class]="'toast-' + toast.type">
          <span class="toast-icon" aria-hidden="true">{{ iconFor(toast.type) }}</span>
          <span class="toast-message">{{ toast.message }}</span>
          <button type="button" class="toast-dismiss" aria-label="Dismiss" (click)="toastService.dismiss(toast.id)">
            &times;
          </button>
        </div>
      }
    </div>
  `,
  styles: [`
    .toast-icon { font-size: 16px; line-height: 1.4; }
    .toast-message { flex: 1; font-size: 13.5px; }
    .toast-dismiss {
      border: none;
      background: transparent;
      cursor: pointer;
      font-size: 16px;
      color: var(--color-text-muted);
      line-height: 1;
      padding: 0;
    }
    .toast-dismiss:hover { color: var(--color-text-primary); }
  `]
})
export class ToastContainerComponent {
  readonly toastService = inject(ToastService);

  iconFor(type: string): string {
    switch (type) {
      case 'success': return '✓';
      case 'error': return '!';
      case 'warning': return '⚠';
      default: return 'ℹ';
    }
  }
}
