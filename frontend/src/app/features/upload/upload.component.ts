import { CommonModule } from '@angular/common';
import { Component } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { ProjectService } from '../../core/project.service';

@Component({
  selector: 'app-upload',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './upload.component.html'
})
export class UploadComponent {
  projectName = '';
  files: File[] = [];
  isDragging = false;
  isSubmitting = false;
  errorMessage = '';

  readonly acceptedExtensions = ['.txt', '.pdf', '.eml', '.mbox'];

  constructor(private projectService: ProjectService, private router: Router) {}

  get canAnalyze(): boolean {
    return this.projectName.trim().length > 0 && this.files.length > 0 && !this.isSubmitting;
  }

  onDragOver(event: DragEvent): void {
    event.preventDefault();
    this.isDragging = true;
  }

  onDragLeave(event: DragEvent): void {
    event.preventDefault();
    this.isDragging = false;
  }

  onDrop(event: DragEvent): void {
    event.preventDefault();
    this.isDragging = false;
    if (event.dataTransfer?.files) {
      this.addFiles(Array.from(event.dataTransfer.files));
    }
  }

  onFileInputChange(event: Event): void {
    const input = event.target as HTMLInputElement;
    if (input.files) {
      this.addFiles(Array.from(input.files));
    }
    input.value = '';
  }

  removeFile(file: File): void {
    this.files = this.files.filter((f) => f !== file);
  }

  private addFiles(newFiles: File[]): void {
    this.files = [...this.files, ...newFiles];
  }

  analyze(): void {
    if (!this.canAnalyze) {
      return;
    }
    this.isSubmitting = true;
    this.errorMessage = '';
    this.projectService.upload(this.projectName.trim(), this.files).subscribe({
      next: (res) => this.router.navigate(['/processing', res.projectId]),
      error: () => {
        this.isSubmitting = false;
        this.errorMessage = 'Upload failed. Check that the backend is running and try again.';
      }
    });
  }
}
