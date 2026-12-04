import type { PlaceDto } from "@/entities/place";
import type { PlanStatus } from "../model/types";

export interface PlanItemDto {
  id: string;
  place: PlaceDto;
  fixedTime: string | null;
  visited: boolean;
}

export interface RouteSuggestionDto {
  itemIds: string[];
  currentMinutes: number;
  suggestedMinutes: number;
  improved: boolean;
  estimated: boolean;
  walkingLimited: boolean;
}

export interface RouteLegsDto {
  legs: {
    fromItemId: string;
    toItemId: string;
    minutes: number;
    meters: number;
    estimated: boolean;
    path: { lat: number; lng: number }[];
  }[];
  totalMinutes: number;
  estimated: boolean;
}

export interface PlanDto {
  id: string;
  title: string;
  date: string;
  region: string;
  memo: string | null;
  status: PlanStatus;
  items: PlanItemDto[];
}
