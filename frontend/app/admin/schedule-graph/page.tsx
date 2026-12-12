"use client";

import "@xyflow/react/dist/style.css";

import {
  Background,
  Controls,
  Handle,
  MarkerType,
  MiniMap,
  Position,
  ReactFlow,
  useEdgesState,
  useNodesState,
  type Edge,
  type Node,
  type NodeProps,
  type ReactFlowInstance,
} from "@xyflow/react";
import { useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { fetchApi, scheduleApi } from "@/lib/api";
import type { Group, Room, ScheduleGraphEdge, ScheduleGraphNode, ScheduleVersion } from "@/types/schedule";

type GraphNodeData = { node: ScheduleGraphNode; dimmed: boolean; selected: boolean };

interface GeneratorResult {
  generatedCount: number;
  conflictsCount: number;
  unplacedCount: number;
  unplaced: string[];
  message: string;
  versionId?: string | null;
  versionName?: string | null;
}

const STATUS_META: Record<ScheduleGraphNode["status"], { label: string; bg: string; border: string; text: string; badge: string }> = {
  CONFLICT: { label: "Конфликт", bg: "#fef2f2", border: "#dc2626", text: "#991b1b", badge: "bg-red-100 text-red-700" },
  CONDUCTED: { label: "Проведено", bg: "#f0fdf4", border: "#16a34a", text: "#166534", badge: "bg-green-100 text-green-700" },
  PUBLISHED: { label: "Опубликовано", bg: "#f0fdf4", border: "#16a34a", text: "#166534", badge: "bg-green-100 text-green-700" },
  DRAFT: { label: "Черновик", bg: "#f8fafc", border: "#94a3b8", text: "#475569", badge: "bg-slate-100 text-slate-700" },
};

function ScheduleNode({ data }: NodeProps<Node<GraphNodeData>>) {
  const meta = STATUS_META[data.node.status];
  return (
    <div
      className="rounded-lg border-2 px-3 py-2 shadow-sm transition-opacity"
      style={{
        width: 280,
        background: meta.bg,
        borderColor: meta.border,
        opacity: data.dimmed ? 0.25 : 1,
        boxShadow: data.selected ? `0 0 0 3px ${meta.border}33` : undefined,
      }}
    >
      <Handle type="target" position={Position.Left} className="!h-2 !w-2 !border-0 !bg-slate-400" />
      <Handle type="source" position={Position.Right} className="!h-2 !w-2 !border-0 !bg-slate-400" />
      <div className="mb-1 flex items-center justify-between gap-2">
        <span className="truncate text-[11px] font-semibold uppercase tracking-wide" style={{ color: meta.text }}>
          {meta.label}
        </span>
        <span className="shrink-0 text-[10px] text-slate-500">{data.node.time || "—"}</span>
      </div>
      <div className="text-sm font-semibold leading-snug text-slate-900">{data.node.groupName}</div>
      <div className="mt-0.5 truncate text-xs text-slate-700">{data.node.subjectName}</div>
      <div className="mt-1 truncate text-[11px] text-slate-500">{data.node.teacherName || "Преподаватель не указан"}</div>
      <div className="mt-1 flex items-center justify-between gap-2 text-[10px] text-slate-500">
        <span className="truncate">{data.node.roomName}</span>
        <span className="shrink-0">{formatDate(data.node.date)}</span>
      </div>

    </div>
  );
}

const nodeTypes = { scheduleNode: ScheduleNode };

function formatDate(value: string) {
  if (!value) return "";
  const [y, m, d] = value.split("-");
  return y && m && d ? `${d}.${m}.${y}` : value;
}

function statusLabel(version: ScheduleVersion) {
  const bits = [version.status === "PUBLISHED" ? "опубликована" : "черновик"];
  if (version.isActive) bits.push("активная");
  return bits.join(", ");
}

function buildGraph(
  nodesData: ScheduleGraphNode[],
  edgesData: ScheduleGraphEdge[],
  filters: { groupId: string; teacherId: string; conflictsOnly: boolean; selectedId: string | null },
): { nodes: Node<GraphNodeData>[]; edges: Edge[] } {
  const selected = filters.selectedId;
  const visibleNodes = nodesData.filter((node) => {
    if (filters.groupId && node.groupId !== filters.groupId) return false;
    if (filters.teacherId && node.teacherId !== filters.teacherId) return false;
    if (filters.conflictsOnly && node.status !== "CONFLICT") return false;
    return true;
  });
  const visibleIds = new Set(visibleNodes.map((n) => n.id));

  const sorted = [...visibleNodes].sort((a, b) => {
    const d = a.date.localeCompare(b.date);
    if (d !== 0) return d;
    const p = (a.pairNumber ?? 99) - (b.pairNumber ?? 99);
    if (p !== 0) return p;
    return a.groupName.localeCompare(b.groupName, "ru");
  });
  const byDate = new Map<string, ScheduleGraphNode[]>();
  for (const node of sorted) {
    const key = node.date || "no-date";
    const list = byDate.get(key) ?? [];
    list.push(node);
    byDate.set(key, list);
  }

  const positions = new Map<string, { x: number; y: number }>();
  let col = 0;
  for (const [, list] of byDate) {
    list.forEach((node, row) => {
      positions.set(node.id, { x: col * 360, y: row * 130 });
    });
    col += 1;
  }

  const connectedToSelected = new Set<string>();
  if (selected) {
    for (const edge of edgesData) {
      if (edge.from === selected) connectedToSelected.add(edge.to);
      if (edge.to === selected) connectedToSelected.add(edge.from);
    }
  }

  const nodes: Node<GraphNodeData>[] = visibleNodes.map((node) => {
    const focused = !selected || node.id === selected || connectedToSelected.has(node.id);
    return {
      id: node.id,
      type: "scheduleNode",
      position: positions.get(node.id) ?? { x: 0, y: 0 },
      data: { node, dimmed: !focused, selected: node.id === selected },
      draggable: true,
    };
  });

  const edges: Edge[] = edgesData
    .filter((edge) => visibleIds.has(edge.from) && visibleIds.has(edge.to))
    .filter((edge) => !selected || edge.from === selected || edge.to === selected)
    .map((edge) => ({
      id: edge.id,
      source: edge.from,
      target: edge.to,
      label: edge.label,
      animated: edge.type === "HARD",
      style: { stroke: edge.type === "HARD" ? "#dc2626" : "#d97706", strokeWidth: 2 },
      labelStyle: { fontSize: 10, fill: "#334155" },
      markerEnd: { type: MarkerType.ArrowClosed, color: edge.type === "HARD" ? "#dc2626" : "#d97706" },
    }));

  return { nodes, edges };
}

function GraphCanvas({
  graphNodes,
  graphEdges,
  onSelectNode,
  onSelectEdge,
}: {
  graphNodes: Node<GraphNodeData>[];
  graphEdges: Edge[];
  onSelectNode: (id: string | null) => void;
  onSelectEdge: (id: string | null) => void;
}) {
  const [instance, setInstance] = useState<ReactFlowInstance<Node<GraphNodeData>, Edge> | null>(null);
  const [nodes, , onNodesChange] = useNodesState<Node<GraphNodeData>>(graphNodes);
  const [edges, , onEdgesChange] = useEdgesState<Edge>(graphEdges);

  return (
    <div className="h-full min-h-[78vh] w-full overflow-hidden rounded-xl border border-gray-200 bg-slate-50">
      <ReactFlow
        nodes={nodes}
        edges={edges}
        onNodesChange={onNodesChange}
        onEdgesChange={onEdgesChange}
        nodeTypes={nodeTypes}
        fitView
        fitViewOptions={{ padding: 0.2 }}
        minZoom={0.1}
        maxZoom={1.8}
        onInit={setInstance}
        onNodeClick={(_, node) => { onSelectNode(node.id); onSelectEdge(null); }}
        onEdgeClick={(_, edge) => { onSelectEdge(edge.id); onSelectNode(null); }}
        onPaneClick={() => { onSelectNode(null); onSelectEdge(null); }}
      >
        <Background gap={20} color="#dbe3ee" />
        <MiniMap
          nodeColor={(node) => STATUS_META[(node.data as GraphNodeData).node.status].border}
          pannable
          zoomable
        />
        <Controls showInteractive={false} />
        <div className="absolute right-3 top-3 z-10 flex gap-2">
          <button type="button" className="rounded-md border bg-white px-2 py-1 text-xs shadow-sm" onClick={() => instance?.zoomIn()}>+</button>
          <button type="button" className="rounded-md border bg-white px-2 py-1 text-xs shadow-sm" onClick={() => instance?.zoomOut()}>−</button>
          <button type="button" className="rounded-md border bg-white px-2 py-1 text-xs shadow-sm" onClick={() => instance?.fitView({ padding: 0.2 })}>Сбросить</button>
        </div>
      </ReactFlow>
    </div>
  );
}

const DEFAULT_GEN_START = (() => {
  const d = new Date();
  return d.toISOString().slice(0, 10);
})();
const DEFAULT_GEN_END = (() => {
  const d = new Date();
  d.setDate(d.getDate() + 6);
  return d.toISOString().slice(0, 10);
})();

export default function ScheduleGraphPage() {
  const queryClient = useQueryClient();
  const [selectedVersionId, setSelectedVersionId] = useState("");
  const [groupFilter, setGroupFilter] = useState("");
  const [teacherFilter, setTeacherFilter] = useState("");
  const [conflictsOnly, setConflictsOnly] = useState(false);
  const [selectedNodeId, setSelectedNodeId] = useState<string | null>(null);
  const [selectedEdgeId, setSelectedEdgeId] = useState<string | null>(null);
  const [modalOpen, setModalOpen] = useState(false);
  const [genStartDate, setGenStartDate] = useState(DEFAULT_GEN_START);
  const [genEndDate, setGenEndDate] = useState(DEFAULT_GEN_END);
  const [genGroupIds, setGenGroupIds] = useState<string[]>([]);
  const [genRoomIds, setGenRoomIds] = useState<string[]>([]);
  const [genMessage, setGenMessage] = useState<string | null>(null);

  const versionsQuery = useQuery({ queryKey: ["schedule-versions"], queryFn: () => scheduleApi.getVersions() });
  const versions = useMemo(() => versionsQuery.data ?? [], [versionsQuery.data]);
  const defaultVersionId = useMemo(() => versions.find((v) => v.isActive)?.id ?? versions[0]?.id ?? "", [versions]);
  const effectiveVersionId = selectedVersionId || defaultVersionId;

  const graphQuery = useQuery({
    queryKey: ["schedule-graph", effectiveVersionId],
    queryFn: () => scheduleApi.getGraph(effectiveVersionId || undefined),
    enabled: Boolean(effectiveVersionId) || versionsQuery.isSuccess,
  });

  const groupsQuery = useQuery({ queryKey: ["groups"], queryFn: () => scheduleApi.getGroups(), enabled: modalOpen });
  const roomsQuery = useQuery({ queryKey: ["rooms"], queryFn: () => scheduleApi.getRooms(), enabled: modalOpen });
  const groups = useMemo(() => (groupsQuery.data ?? []) as Group[], [groupsQuery.data]);
  const rooms = useMemo(() => (roomsQuery.data ?? []) as Room[], [roomsQuery.data]);

  const graph = graphQuery.data;
  const allNodes = useMemo(() => graph?.nodes ?? [], [graph]);
  const allEdges = useMemo(() => graph?.edges ?? [], [graph]);

  const groupOptions = useMemo(() => {
    const map = new Map<string, string>();
    for (const node of allNodes) if (node.groupId) map.set(node.groupId, node.groupName);
    return Array.from(map.entries()).sort((a, b) => a[1].localeCompare(b[1], "ru"));
  }, [allNodes]);

  const teacherOptions = useMemo(() => {
    const map = new Map<string, string>();
    for (const node of allNodes) if (node.teacherId) map.set(node.teacherId, node.teacherName || node.teacherId);
    return Array.from(map.entries()).sort((a, b) => a[1].localeCompare(b[1], "ru"));
  }, [allNodes]);

  const { nodes, edges } = useMemo(
    () => buildGraph(allNodes, allEdges, { groupId: groupFilter, teacherId: teacherFilter, conflictsOnly, selectedId: selectedNodeId }),
    [allNodes, allEdges, groupFilter, teacherFilter, conflictsOnly, selectedNodeId],
  );

  const selectedNode = useMemo(() => allNodes.find((n) => n.id === selectedNodeId) ?? null, [allNodes, selectedNodeId]);
  const selectedEdge = useMemo(() => allEdges.find((e) => e.id === selectedEdgeId) ?? null, [allEdges, selectedEdgeId]);
  const selectedNodeEdges = useMemo(() => allEdges.filter((e) => e.from === selectedNodeId || e.to === selectedNodeId), [allEdges, selectedNodeId]);

  const generateMutation = useMutation({
    mutationFn: () => fetchApi<GeneratorResult>("/admin/generator/run", {
      method: "POST",
      body: JSON.stringify({
        startDate: genStartDate,
        endDate: genEndDate,
        groupIds: genGroupIds,
        roomIds: genRoomIds,
        avoidTeacherConflicts: true,
        avoidRoomConflicts: true,
        avoidGroupConflicts: true,
        respectRoomTypes: true,
        respectTeacherNorm: true,
        groupLecturesIntoStreams: true,
        maxPairsPerDayPerGroup: 5,
        constraints: {},
      }),
    }),
    onSuccess: (data) => {
      setGenMessage(data.message || `Сгенерировано: ${data.generatedCount}`);
      setModalOpen(false);
      queryClient.invalidateQueries({ queryKey: ["schedule-versions"] });
      queryClient.invalidateQueries({ queryKey: ["schedule-graph"] });
      if (data.versionId) setSelectedVersionId(data.versionId);
    },
  });

  const stats = useMemo(() => {
    const conflicts = allNodes.filter((n) => n.status === "CONFLICT").length;
    return { total: allNodes.length, conflicts, edges: allEdges.length };
  }, [allNodes, allEdges]);

  const canvasKey = `${effectiveVersionId}|${groupFilter}|${teacherFilter}|${conflictsOnly}|${allNodes.length}|${allEdges.length}`;

  return (
    <div className="space-y-4 p-4 md:p-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Граф расписания</h1>
          <p className="mt-1 text-sm text-slate-500">Занятия, конфликты и проведение по выбранной версии расписания.</p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button type="button" onClick={() => queryClient.invalidateQueries({ queryKey: ["schedule-graph", effectiveVersionId] })} className="rounded-md border border-gray-300 bg-white px-3 py-2 text-sm hover:bg-gray-50">Обновить граф</button>
          <button type="button" onClick={() => { setGenMessage(null); setGenGroupIds(groupFilter ? [groupFilter] : []); setGenRoomIds([]); setModalOpen(true); }} className="rounded-md bg-blue-600 px-3 py-2 text-sm font-medium text-white hover:bg-blue-700">Сгенерировать расписание</button>
        </div>
      </div>

      {genMessage ? <div className="rounded-md border border-green-200 bg-green-50 px-3 py-2 text-sm text-green-800">{genMessage}</div> : null}

      <div className="grid gap-3 rounded-xl border border-gray-200 bg-white p-4 md:grid-cols-2 xl:grid-cols-5">
        <label className="block">
          <span className="mb-1 block text-xs font-medium text-slate-600">Версия расписания</span>
          <select value={effectiveVersionId} onChange={(e) => { setSelectedVersionId(e.target.value); setSelectedNodeId(null); setSelectedEdgeId(null); }} className="w-full rounded-md border border-gray-300 px-3 py-2 text-sm">
            {versions.length === 0 ? <option value="">Нет версий</option> : null}
            {versions.map((v) => <option key={v.id} value={v.id}>{v.name} ({statusLabel(v)})</option>)}
          </select>
        </label>
        <label className="block">
          <span className="mb-1 block text-xs font-medium text-slate-600">Группа</span>
          <select value={groupFilter} onChange={(e) => setGroupFilter(e.target.value)} className="w-full rounded-md border border-gray-300 px-3 py-2 text-sm">
            <option value="">Все группы</option>
            {groupOptions.map(([id, name]) => <option key={id} value={id}>{name}</option>)}
          </select>
        </label>
        <label className="block">
          <span className="mb-1 block text-xs font-medium text-slate-600">Преподаватель</span>
          <select value={teacherFilter} onChange={(e) => setTeacherFilter(e.target.value)} className="w-full rounded-md border border-gray-300 px-3 py-2 text-sm">
            <option value="">Все преподаватели</option>
            {teacherOptions.map(([id, name]) => <option key={id} value={id}>{name}</option>)}
          </select>
        </label>
        <label className="flex items-end gap-2 pb-2 text-sm text-slate-700">
          <input type="checkbox" checked={conflictsOnly} onChange={(e) => setConflictsOnly(e.target.checked)} />
          Только конфликты
        </label>
        <div className="flex items-end gap-3 text-xs text-slate-500">
          <span>Узлов: <b className="text-slate-800">{stats.total}</b></span>
          <span>Связей: <b className="text-slate-800">{stats.edges}</b></span>
          <span>Конфликтов: <b className={stats.conflicts ? "text-red-700" : "text-slate-800"}>{stats.conflicts}</b></span>
        </div>
      </div>

      <div className="grid gap-4 xl:grid-cols-[minmax(0,1fr)_360px]">
        <div className="min-w-0">
          {graphQuery.isLoading ? (
            <div className="flex h-[78vh] items-center justify-center rounded-xl border border-gray-200 bg-white text-sm text-slate-500">Загрузка графа...</div>
          ) : graphQuery.isError ? (
            <div className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-700">
              Не удалось загрузить граф.
              <div className="mt-1 text-xs text-red-600">{graphQuery.error instanceof Error ? graphQuery.error.message : "Неизвестная ошибка"}</div>
            </div>
          ) : nodes.length === 0 ? (
            <div className="flex h-[78vh] items-center justify-center rounded-xl border border-dashed border-gray-300 bg-white text-sm text-slate-500">
              Нет занятий для выбранной версии или фильтров.
            </div>
          ) : (
            <GraphCanvas
              key={canvasKey}
              graphNodes={nodes}
              graphEdges={edges}
              onSelectNode={setSelectedNodeId}
              onSelectEdge={setSelectedEdgeId}
            />
          )}
          <div className="mt-3 flex flex-wrap gap-3 text-xs text-slate-600">
            {(["CONFLICT", "CONDUCTED", "PUBLISHED", "DRAFT"] as const).map((status) => (
              <span key={status} className="inline-flex items-center gap-2">
                <span className="h-3 w-3 rounded-sm border" style={{ background: STATUS_META[status].bg, borderColor: STATUS_META[status].border }} />
                {STATUS_META[status].label}
              </span>
            ))}
            <span className="inline-flex items-center gap-2"><span className="h-0 w-5 border-t-2 border-red-600" />Жёсткий конфликт</span>
            <span className="inline-flex items-center gap-2"><span className="h-0 w-5 border-t-2 border-amber-500" />Мягкий конфликт</span>
          </div>
        </div>

        <aside className="rounded-xl border border-gray-200 bg-white p-4">
          <h2 className="text-sm font-semibold text-slate-900">Детали</h2>
          {!selectedNode && !selectedEdge ? (
            <p className="mt-3 text-sm text-slate-500">Выберите узел или связь, чтобы увидеть подробности.</p>
          ) : null}

          {selectedNode ? (
            <div className="mt-3 space-y-3 text-sm">
              <div>
                <span className={`inline-flex rounded-full px-2 py-0.5 text-xs font-medium ${STATUS_META[selectedNode.status].badge}`}>{STATUS_META[selectedNode.status].label}</span>
              </div>
              <Detail label="Группа" value={selectedNode.groupName} />
              <Detail label="Дисциплина" value={selectedNode.subjectName} />
              <Detail label="Преподаватель" value={selectedNode.teacherName || "—"} />
              <Detail label="Аудитория" value={selectedNode.roomName} />
              <Detail label="Дата" value={formatDate(selectedNode.date)} />
              <Detail label="Пара" value={selectedNode.pairNumber ? `${selectedNode.pairNumber} пара (${selectedNode.time})` : selectedNode.time || "—"} />
              <Detail label="Тип" value={selectedNode.lessonType || "—"} />
              <Detail label="Проведено" value={selectedNode.conducted ? "Да" : "Нет"} />
              <div>
                <div className="text-xs font-medium text-slate-500">Конфликты</div>
                {selectedNode.conflicts.length === 0 ? (
                  <div className="mt-1 text-sm text-slate-700">Нет</div>
                ) : (
                  <ul className="mt-1 space-y-1 text-sm text-red-700">
                    {selectedNode.conflicts.map((c) => <li key={c}>• {c}</li>)}
                  </ul>
                )}
              </div>
              {selectedNodeEdges.length > 0 ? (
                <div>
                  <div className="text-xs font-medium text-slate-500">Связанные конфликты</div>
                  <ul className="mt-1 space-y-1 text-xs text-slate-700">
                    {selectedNodeEdges.map((edge) => <li key={edge.id}>• {edge.label}</li>)}
                  </ul>
                </div>
              ) : null}
            </div>
          ) : null}

          {selectedEdge && !selectedNode ? (
            <div className="mt-3 space-y-3 text-sm">
              <Detail label="Тип" value={selectedEdge.type === "HARD" ? "Жёсткий конфликт" : "Мягкий конфликт"} />
              <Detail label="Причина" value={selectedEdge.label} />
              <Detail label="От" value={allNodes.find((n) => n.id === selectedEdge.from)?.label || selectedEdge.from} />
              <Detail label="К" value={allNodes.find((n) => n.id === selectedEdge.to)?.label || selectedEdge.to} />
            </div>
          ) : null}
        </aside>
      </div>

      {modalOpen ? (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4">
          <div className="max-h-[90vh] w-full max-w-3xl overflow-auto rounded-xl bg-white p-5 shadow-xl">
            <div className="flex items-start justify-between gap-3">
              <div>
                <h2 className="text-lg font-semibold text-slate-900">Генерация расписания</h2>
                <p className="mt-1 text-sm text-slate-500">Выберите период и при необходимости ограничьте группы и аудитории. Если ничего не выбрано, генерация запустится по всем группам/аудиториям.</p>
              </div>
              <button type="button" onClick={() => setModalOpen(false)} className="rounded-md border px-2 py-1 text-sm">Закрыть</button>
            </div>

            <div className="mt-4 grid gap-4 md:grid-cols-2">
              <label className="block">
                <span className="mb-1 block text-xs font-medium text-slate-600">Дата начала</span>
                <input type="date" value={genStartDate} onChange={(e) => setGenStartDate(e.target.value)} className="w-full rounded-md border border-gray-300 px-3 py-2 text-sm" />
              </label>
              <label className="block">
                <span className="mb-1 block text-xs font-medium text-slate-600">Дата окончания</span>
                <input type="date" value={genEndDate} onChange={(e) => setGenEndDate(e.target.value)} className="w-full rounded-md border border-gray-300 px-3 py-2 text-sm" />
              </label>
            </div>

            <div className="mt-4 grid gap-4 md:grid-cols-2">
              <div>
                <div className="mb-2 flex items-center justify-between">
                  <span className="text-xs font-medium text-slate-600">Группы {genGroupIds.length > 0 ? `(выбрано: ${genGroupIds.length})` : "(все)"}</span>
                  <button type="button" className="text-xs text-blue-600" onClick={() => setGenGroupIds(genGroupIds.length === groups.length ? [] : groups.map((g) => g.id))}>
                    {genGroupIds.length === groups.length ? "Снять все" : "Выбрать все"}
                  </button>
                </div>
                <div className="max-h-56 overflow-auto rounded-md border border-gray-200 p-2">
                  {groupsQuery.isLoading ? <div className="text-xs text-slate-500">Загрузка...</div> : groups.length === 0 ? <div className="text-xs text-slate-500">Нет групп</div> : groups.map((group) => (
                    <label key={group.id} className="flex items-center gap-2 py-1 text-sm">
                      <input type="checkbox" checked={genGroupIds.includes(group.id)} onChange={(e) => setGenGroupIds((prev) => e.target.checked ? [...prev, group.id] : prev.filter((id) => id !== group.id))} />
                      <span>{group.name}</span>
                    </label>
                  ))}
                </div>
              </div>
              <div>
                <div className="mb-2 flex items-center justify-between">
                  <span className="text-xs font-medium text-slate-600">Аудитории {genRoomIds.length > 0 ? `(выбрано: ${genRoomIds.length})` : "(все)"}</span>
                  <button type="button" className="text-xs text-blue-600" onClick={() => setGenRoomIds(genRoomIds.length === rooms.length ? [] : rooms.map((r) => r.id))}>
                    {genRoomIds.length === rooms.length ? "Снять все" : "Выбрать все"}
                  </button>
                </div>
                <div className="max-h-56 overflow-auto rounded-md border border-gray-200 p-2">
                  {roomsQuery.isLoading ? <div className="text-xs text-slate-500">Загрузка...</div> : rooms.length === 0 ? <div className="text-xs text-slate-500">Нет аудиторий</div> : rooms.map((room) => (
                    <label key={room.id} className="flex items-center gap-2 py-1 text-sm">
                      <input type="checkbox" checked={genRoomIds.includes(room.id)} onChange={(e) => setGenRoomIds((prev) => e.target.checked ? [...prev, room.id] : prev.filter((id) => id !== room.id))} />
                      <span>{room.number}{room.building ? `, ${room.building}` : ""}</span>
                    </label>
                  ))}
                </div>
              </div>
            </div>

            {generateMutation.isError ? (
              <div className="mt-4 rounded-md border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-700">
                {generateMutation.error instanceof Error ? generateMutation.error.message : "Ошибка генерации"}
              </div>
            ) : null}

            <div className="mt-4 rounded-md border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-800">
              Будет использовано: группы — {genGroupIds.length > 0 ? `${genGroupIds.length} выбрано` : `все (${groups.length})`}, аудитории — {genRoomIds.length > 0 ? `${genRoomIds.length} выбрано` : `все (${rooms.length})`}.
              Для быстрого результата выберите только нужные группы.
            </div>

            <div className="mt-5 flex items-center justify-end gap-2">
              <button type="button" onClick={() => setModalOpen(false)} className="rounded-md border border-gray-300 px-3 py-2 text-sm">Отмена</button>
              <button
                type="button"
                onClick={() => generateMutation.mutate()}
                disabled={generateMutation.isPending || !genStartDate || !genEndDate || genEndDate < genStartDate}
                className="rounded-md bg-blue-600 px-3 py-2 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-50"
              >
                {generateMutation.isPending ? "Генерация..." : "Сгенерировать"}
              </button>
            </div>
          </div>
        </div>
      ) : null}
    </div>
  );
}

function Detail({ label, value }: { label: string; value: string }) {
  return (
    <div>
      <div className="text-xs font-medium text-slate-500">{label}</div>
      <div className="mt-0.5 text-sm text-slate-800">{value}</div>
    </div>
  );
}
