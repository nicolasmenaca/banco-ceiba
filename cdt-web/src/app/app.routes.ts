import { Routes } from '@angular/router';
import { MisCdts } from './cdts/mis-cdts/mis-cdts';

export const routes: Routes = [
  { path: '', component: MisCdts, title: 'Mis CDT — Banco Ceiba' },
  { path: '**', redirectTo: '' },
];
