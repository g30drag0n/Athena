import { CommonModule } from '@angular/common';
import { AfterViewInit, Component, ElementRef, OnInit, ViewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { DataSet } from 'vis-data';
import { Network, Edge, Node } from 'vis-network';
import { ProjectService } from '../../core/project.service';
import { EntityDto, EntityType, GraphResponse, ProjectResponse, RelationshipDto } from '../../core/models';
import { ENTITY_COLORS, ENTITY_TYPES } from './entity-colors';

interface RelatedItem {
  entity: EntityDto;
  relationship: RelationshipDto;
  direction: 'outgoing' | 'incoming';
}

@Component({
  selector: 'app-graph-viewer',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './graph-viewer.component.html'
})
export class GraphViewerComponent implements OnInit, AfterViewInit {
  @ViewChild('canvas') canvasRef!: ElementRef<HTMLDivElement>;

  project: ProjectResponse | null = null;
  graph: GraphResponse | null = null;

  readonly entityTypes = ENTITY_TYPES;
  readonly colors = ENTITY_COLORS;

  searchTerm = '';
  activeTypes = new Set<EntityType>(ENTITY_TYPES);

  selectedEntity: EntityDto | null = null;
  relatedItems: RelatedItem[] = [];

  private projectId = '';
  private network?: Network;
  private nodesDataSet?: DataSet<Node>;
  private entityById = new Map<string, EntityDto>();

  constructor(private route: ActivatedRoute, private projectService: ProjectService) {}

  ngOnInit(): void {
    this.projectId = this.route.snapshot.paramMap.get('id') ?? '';
    this.projectService.getProject(this.projectId).subscribe((p) => (this.project = p));
    this.projectService.getGraph(this.projectId).subscribe((g) => {
      this.graph = g;
      this.entityById = new Map(g.entities.map((e) => [e.id, e]));
      this.renderNetwork();
    });
  }

  ngAfterViewInit(): void {
    if (this.graph) {
      this.renderNetwork();
    }
  }

  get filteredEntities(): EntityDto[] {
    if (!this.graph) {
      return [];
    }
    const term = this.searchTerm.trim().toLowerCase();
    return this.graph.entities.filter(
      (e) => this.activeTypes.has(e.type) && (term === '' || e.name.toLowerCase().includes(term))
    );
  }

  toggleType(type: EntityType): void {
    if (this.activeTypes.has(type)) {
      this.activeTypes.delete(type);
    } else {
      this.activeTypes.add(type);
    }
    this.applyFilter();
  }

  isTypeActive(type: EntityType): boolean {
    return this.activeTypes.has(type);
  }

  onSearchChange(): void {
    this.applyFilter();
  }

  selectEntity(entity: EntityDto): void {
    this.selectedEntity = entity;
    this.relatedItems = this.computeRelated(entity.id);
    this.network?.selectNodes([entity.id]);
  }

  closeDetail(): void {
    this.selectedEntity = null;
    this.relatedItems = [];
    this.network?.unselectAll();
  }

  exportCypher(): void {
    window.open(this.projectService.cypherDownloadUrl(this.projectId), '_blank');
  }

  confidencePercent(value: number | null): number {
    return value === null ? 0 : Math.round(value * 100);
  }

  relationLabel(item: RelatedItem): string {
    if (!this.selectedEntity) {
      return '';
    }
    return item.direction === 'outgoing'
      ? `${this.selectedEntity.name} —[${item.relationship.type}]→ ${item.entity.name}`
      : `${item.entity.name} —[${item.relationship.type}]→ ${this.selectedEntity.name}`;
  }

  private computeRelated(entityId: string): RelatedItem[] {
    if (!this.graph) {
      return [];
    }
    const items: RelatedItem[] = [];
    for (const rel of this.graph.relationships) {
      if (rel.sourceId === entityId) {
        const target = this.entityById.get(rel.targetId);
        if (target) {
          items.push({ entity: target, relationship: rel, direction: 'outgoing' });
        }
      } else if (rel.targetId === entityId) {
        const source = this.entityById.get(rel.sourceId);
        if (source) {
          items.push({ entity: source, relationship: rel, direction: 'incoming' });
        }
      }
    }
    return items;
  }

  private renderNetwork(): void {
    if (!this.graph || !this.canvasRef) {
      return;
    }

    const nodes = this.graph.entities.map((e) => this.toNode(e));
    const edges: Edge[] = this.graph.relationships.map((r) => ({
      id: r.id,
      from: r.sourceId,
      to: r.targetId,
      label: r.type,
      title: r.evidence ?? undefined
    }));

    this.nodesDataSet = new DataSet<Node>(nodes);
    const edgesDataSet = new DataSet<Edge>(edges);

    this.network = new Network(
      this.canvasRef.nativeElement,
      { nodes: this.nodesDataSet, edges: edgesDataSet },
      {
        nodes: {
          shape: 'box',
          size: 22,
          margin: { top: 12, right: 12, bottom: 12, left: 12 },
          font: { color: '#111111', size: 13, face: 'monospace', bold: { color: '#111111' } },
          borderWidth: 3,
          borderWidthSelected: 4,
          shapeProperties: { borderRadius: 0 },
          shadow: { enabled: true, color: '#000000', size: 0, x: 5, y: 5 }
        },
        edges: {
          arrows: { to: { enabled: true, scaleFactor: 0.8 } },
          color: { color: '#111111', highlight: '#111111', opacity: 1 },
          width: 2.5,
          smooth: false,
          font: {
            color: '#111111',
            size: 10,
            face: 'monospace',
            strokeWidth: 0,
            align: 'top',
            background: '#E4D9B8'
          }
        },
        physics: {
          stabilization: { iterations: 150 },
          barnesHut: { gravitationalConstant: -8000, springLength: 140 }
        },
        interaction: {
          hover: true,
          tooltipDelay: 200
        }
      }
    );

    this.network.on('click', (params) => {
      if (params.nodes.length > 0) {
        const entity = this.entityById.get(params.nodes[0]);
        if (entity) {
          this.selectedEntity = entity;
          this.relatedItems = this.computeRelated(entity.id);
        }
      } else {
        this.closeDetail();
      }
    });

    this.applyFilter();
  }

  private toNode(entity: EntityDto): Node {
    const color = this.colors[entity.type];
    return {
      id: entity.id,
      label: entity.name,
      color: { background: color, border: '#111111', highlight: { background: color, border: '#111111' } }
    };
  }

  private applyFilter(): void {
    if (!this.graph || !this.nodesDataSet) {
      return;
    }
    const term = this.searchTerm.trim().toLowerCase();
    const updates = this.graph.entities.map((e) => ({
      id: e.id,
      hidden: !this.activeTypes.has(e.type) || (term !== '' && !e.name.toLowerCase().includes(term))
    }));
    this.nodesDataSet.update(updates);
  }
}
