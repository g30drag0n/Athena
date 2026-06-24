import { CommonModule } from '@angular/common';
import { Component, OnDestroy, OnInit } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Subscription, interval } from 'rxjs';
import { switchMap } from 'rxjs/operators';
import { ProjectService } from '../../core/project.service';
import { ProjectStatus } from '../../core/models';

@Component({
  selector: 'app-processing',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './processing.component.html'
})
export class ProcessingComponent implements OnInit, OnDestroy {
  private static readonly STATUS_MESSAGES = [
    'Parsing documents…',
    'Extracting entities…',
    'Mapping relationships…',
    'Building graph…'
  ];

  projectId = '';
  status: ProjectStatus = 'UPLOADED';
  currentMessage = ProcessingComponent.STATUS_MESSAGES[0];

  private pollSub?: Subscription;
  private messageSub?: Subscription;
  private messageIndex = 0;

  constructor(
    private route: ActivatedRoute,
    private router: Router,
    private projectService: ProjectService
  ) {}

  ngOnInit(): void {
    this.projectId = this.route.snapshot.paramMap.get('id') ?? '';

    this.messageSub = interval(1800).subscribe(() => {
      this.messageIndex = (this.messageIndex + 1) % ProcessingComponent.STATUS_MESSAGES.length;
      this.currentMessage = ProcessingComponent.STATUS_MESSAGES[this.messageIndex];
    });

    this.pollSub = interval(3000)
      .pipe(switchMap(() => this.projectService.getProject(this.projectId)))
      .subscribe({
        next: (project) => {
          this.status = project.status;
          if (project.status === 'COMPLETE') {
            this.stopPolling();
            this.router.navigate(['/graph', this.projectId]);
          } else if (project.status === 'FAILED') {
            this.stopPolling();
          }
        },
        error: () => this.stopPolling()
      });
  }

  ngOnDestroy(): void {
    this.stopPolling();
  }

  private stopPolling(): void {
    this.pollSub?.unsubscribe();
    this.messageSub?.unsubscribe();
  }
}
