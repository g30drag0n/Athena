import { EntityType } from '../../core/models';

export const ENTITY_COLORS: Record<EntityType, string> = {
  PERSON: '#7F77DD',
  DECISION: '#D85A30',
  TOPIC: '#378ADD',
  MEETING: '#1D9E75',
  DOCUMENT: '#EF9F27'
};

export const ENTITY_TYPES: EntityType[] = ['PERSON', 'DECISION', 'TOPIC', 'MEETING', 'DOCUMENT'];
