export type ProjectStatus = 'UPLOADED' | 'PROCESSING' | 'COMPLETE' | 'FAILED';

export interface ProjectResponse {
  id: string;
  name: string;
  status: ProjectStatus;
  createdAt: string;
}

export interface UploadResponse {
  projectId: string;
}

export type EntityType = 'PERSON' | 'DECISION' | 'TOPIC' | 'MEETING' | 'DOCUMENT';

export interface EntityDto {
  id: string;
  type: EntityType;
  name: string;
  description: string | null;
  sourceRef: string | null;
}

export interface RelationshipDto {
  id: string;
  sourceId: string;
  targetId: string;
  type: string;
  evidence: string | null;
  confidence: number | null;
}

export interface GraphResponse {
  entities: EntityDto[];
  relationships: RelationshipDto[];
}
