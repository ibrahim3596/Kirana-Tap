import { Component, type ErrorInfo, type ReactNode } from 'react';
import { SITE } from '../config/site';

interface ErrorBoundaryProps {
  children: ReactNode;
}

interface ErrorBoundaryState {
  hasError: boolean;
}

export class ErrorBoundary extends Component<ErrorBoundaryProps, ErrorBoundaryState> {
  state: ErrorBoundaryState = { hasError: false };

  static getDerivedStateFromError(): ErrorBoundaryState {
    return { hasError: true };
  }

  componentDidCatch(_error: Error, _info: ErrorInfo) {
    // Error boundary prevents blank screens on unexpected runtime failures.
  }

  private handleReload = () => {
    window.location.reload();
  };

  render() {
    if (!this.state.hasError) {
      return this.props.children;
    }

    return (
      <div className="flex min-h-screen items-center justify-center bg-canvas px-4 py-12 text-ink">
        <div className="w-full max-w-md rounded-card border border-border bg-surface p-7 text-center shadow-card">
          <h1 className="text-xl font-extrabold tracking-tight text-ink">
            Something went wrong
          </h1>
          <p className="mt-2 text-sm leading-relaxed text-muted">
            We could not display this page. Please reload and try again. If the problem
            continues, email{' '}
            <a
              href={`mailto:${SITE.supportEmail}`}
              className="font-semibold text-emerald-deep hover:underline"
            >
              {SITE.supportEmail}
            </a>
            .
          </p>
          <div className="mt-6 flex flex-col gap-2.5 sm:flex-row sm:justify-center">
            <button
              type="button"
              onClick={this.handleReload}
              className="inline-flex min-h-[44px] items-center justify-center rounded-full bg-ink px-6 text-sm font-bold text-surface transition-colors hover:bg-[#2A3329]"
            >
              Reload page
            </button>
            <a
              href="/"
              className="inline-flex min-h-[44px] items-center justify-center rounded-full border border-outline bg-surface px-6 text-sm font-bold text-ink transition-colors hover:bg-well"
            >
              Go to home
            </a>
          </div>
        </div>
      </div>
    );
  }
}
