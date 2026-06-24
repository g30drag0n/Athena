import { Routes } from '@angular/router';
import { UploadComponent } from './features/upload/upload.component';
import { ProcessingComponent } from './features/processing/processing.component';
import { GraphViewerComponent } from './features/graph/graph-viewer.component';

export const routes: Routes = [
  { path: '', component: UploadComponent },
  { path: 'processing/:id', component: ProcessingComponent },
  { path: 'graph/:id', component: GraphViewerComponent },
  { path: '**', redirectTo: '' }
];
