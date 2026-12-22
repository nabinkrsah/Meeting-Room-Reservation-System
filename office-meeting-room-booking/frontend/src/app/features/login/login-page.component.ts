import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthApiService } from '../../core/api/auth-api.service';
import { AuthSessionService } from '../../core/services/auth-session.service';
import { ToastService } from '../../core/services/toast.service';

interface DemoAccount {
  email: string;
  password: string;
  label: string;
  roleLabel: string;
}

const DEMO_ACCOUNTS: DemoAccount[] = [
  { email: 'employee@demo.internal', password: 'Employee@123', label: 'Alex Rivera', roleLabel: 'Employee' },
  { email: 'employee2@demo.internal', password: 'Employee2@123', label: 'Sam Patel', roleLabel: 'Employee' },
  { email: 'admin@demo.internal', password: 'Admin@123', label: 'Jordan Lee', roleLabel: 'Office Admin' }
];

@Component({
  selector: 'app-login-page',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './login-page.component.html',
  styleUrl: './login-page.component.css'
})
export class LoginPageComponent {
  private readonly fb = inject(FormBuilder);
  private readonly authApi = inject(AuthApiService);
  private readonly session = inject(AuthSessionService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);

  readonly demoAccounts = DEMO_ACCOUNTS;
  readonly mode = signal<'login' | 'register'>('login');
  readonly submitting = signal(false);

  readonly loginForm = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required]]
  });

  readonly registerForm = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(120)]],
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72)]]
  });

  setMode(mode: 'login' | 'register'): void {
    this.mode.set(mode);
  }

  useDemoAccount(account: DemoAccount): void {
    this.mode.set('login');
    this.loginForm.setValue({ email: account.email, password: account.password });
  }

  submitLogin(): void {
    if (this.loginForm.invalid || this.submitting()) {
      this.loginForm.markAllAsTouched();
      return;
    }
    const { email, password } = this.loginForm.getRawValue();
    this.submitting.set(true);

    this.authApi
      .login(email, password)
      .pipe(finalize(() => this.submitting.set(false)))
      .subscribe({
        next: (response) => this.onAuthenticated(response),
        error: () => this.toast.error('Invalid email or password.')
      });
  }

  submitRegister(): void {
    if (this.registerForm.invalid || this.submitting()) {
      this.registerForm.markAllAsTouched();
      return;
    }
    const { name, email, password } = this.registerForm.getRawValue();
    this.submitting.set(true);

    this.authApi
      .register(email, password, name)
      .pipe(finalize(() => this.submitting.set(false)))
      .subscribe({
        next: (response) => {
          this.toast.success('Account created. Welcome to ReserveHub!');
          this.onAuthenticated(response);
        },
        error: () => undefined
      });
  }

  private onAuthenticated(response: Parameters<AuthSessionService['setSession']>[0]): void {
    this.session.setSession(response);
    this.router.navigate(['/explore']);
  }
}
