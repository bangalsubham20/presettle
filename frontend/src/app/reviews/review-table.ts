import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { ReviewSummary } from '../api/review.models';
import { RuleLabelPipe } from './rule-label.pipe';

/** How long a case has waited: "12 min", "2 h 5 min", "1 d 3 h". */
export function waitingLabel(screenedAt: string, now: number): string {
  const minutes = Math.max(0, Math.floor((now - Date.parse(screenedAt)) / 60000));
  if (minutes < 1) {
    return '<1 min';
  }
  if (minutes < 60) {
    return `${minutes} min`;
  }
  const hours = Math.floor(minutes / 60);
  const rest = minutes % 60;
  if (hours < 24) {
    return rest === 0 ? `${hours} h` : `${hours} h ${rest} min`;
  }
  const days = Math.floor(hours / 24);
  const left = hours % 24;
  return left === 0 ? `${days} d` : `${days} d ${left} h`;
}

/** Table of review cases shared by the queue and the history. */
@Component({
  selector: 'app-review-table',
  imports: [CurrencyPipe, DatePipe, RouterLink, RuleLabelPipe],
  template: `
    <table>
      <caption class="visually-hidden">
        Review cases
      </caption>
      <thead>
        <tr>
          <th scope="col">Screened</th>
          <th scope="col" class="number">Amount</th>
          <th scope="col">Debtor</th>
          <th scope="col">Creditor</th>
          <th scope="col">Rules</th>
          <th scope="col">Status</th>
        </tr>
      </thead>
      <tbody>
        @for (item of items(); track item.screeningId) {
          <tr>
            <td>
              <a [routerLink]="['/reviews', item.screeningId]">
                <time [attr.datetime]="item.screenedAt">{{
                  item.screenedAt | date: 'MMM d, HH:mm:ss'
                }}</time>
              </a>
              <!-- The queue also says how long the case has waited; the history does not. -->
              @if (now() !== null) {
                <small class="muted"> · waiting {{ waitingLabel(item.screenedAt, now()!) }}</small>
              }
            </td>
            <td class="number">{{ item.amount | currency: item.currency }}</td>
            <td>
              {{ item.debtorName ?? '—' }}<br /><small class="muted">{{
                item.debtorAccount
              }}</small>
            </td>
            <td>
              {{ item.creditorName ?? '—' }}<br /><small class="muted">{{
                item.creditorAccount
              }}</small>
            </td>
            <td>
              @for (rule of item.rules; track rule) {
                <span class="chip">{{ rule | ruleLabel }}</span>
              }
            </td>
            <td>
              <span class="status" [class]="item.status.toLowerCase()">{{ item.status }}</span>
            </td>
          </tr>
        } @empty {
          <tr>
            <td colspan="6" class="empty">{{ emptyText() }}</td>
          </tr>
        }
      </tbody>
    </table>
  `,
})
export class ReviewTable {
  readonly items = input.required<ReviewSummary[]>();
  readonly emptyText = input('Nothing here.');
  /** The time the wait is measured against, or null to leave the waiting time out. */
  readonly now = input<number | null>(null);

  protected readonly waitingLabel = waitingLabel;
}
