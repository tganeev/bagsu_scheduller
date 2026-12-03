"use client";

import { useEffect, useRef, useState } from "react";
import ChatInput from "@/components/ai/ChatInput";
import ChatMessage, { type ChatMessageData } from "@/components/ai/ChatMessage";
import { ApiError, fetchApi } from "@/lib/api";

const STORAGE_KEY = "ai-assistant-history-v1";

type PendingBulkDelete = {
  group: string;
  date?: string | null;
  startDate?: string | null;
  endDate?: string | null;
  timeSlot?: number | null;
  subject?: string | null;
};

const suggestions = [
  "Привет! Чем ты можешь помочь?",
  "Не ставь Иванова в пятницу",
  "Как избежать конфликтов аудиторий?",
];

function createMessage(role: ChatMessageData["role"], content: string): ChatMessageData {
  return {
    id: `${Date.now()}-${Math.random().toString(36).slice(2)}`,
    role,
    content,
  };
}

function isChatMessage(value: unknown): value is ChatMessageData {
  if (!value || typeof value !== "object") return false;
  const message = value as Partial<ChatMessageData>;
  return (
    typeof message.id === "string" &&
    (message.role === "user" || message.role === "assistant") &&
    typeof message.content === "string"
  );
}

export default function AiAssistantPage() {
  const [messages, setMessages] = useState<ChatMessageData[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [pendingBulkDelete, setPendingBulkDelete] = useState<PendingBulkDelete | null>(null);
  const [hydrated, setHydrated] = useState(false);
  const bottomRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const timeout = window.setTimeout(() => {
      try {
        const saved = localStorage.getItem(STORAGE_KEY);
        if (saved) {
          const parsed: unknown = JSON.parse(saved);
          if (Array.isArray(parsed)) {
            setMessages(parsed.filter(isChatMessage));
          }
        }
      } catch {
        localStorage.removeItem(STORAGE_KEY);
      }
      setHydrated(true);
    }, 0);

    return () => window.clearTimeout(timeout);
  }, []);

  useEffect(() => {
    if (!hydrated) return;
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(messages));
    } catch {
      return;
    }
  }, [messages, hydrated]);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: "smooth" });
  }, [messages, loading]);

  async function handleSend(text: string) {
    if (loading) return;

    const history = messages.slice(-6).map(({ role, content }) => ({ role, content }));
    setError(null);
    setMessages((current) => [...current, createMessage("user", text)]);
    setLoading(true);

    try {
      const data = await fetchApi<{
        reply: string;
        pendingBulkDelete?: PendingBulkDelete | null;
      }>("/admin/ai/chat", {
        method: "POST",
        body: JSON.stringify({ message: text, history, pendingBulkDelete }),
      });
      setPendingBulkDelete(data.pendingBulkDelete ?? null);
      setMessages((current) => [...current, createMessage("assistant", data.reply)]);
    } catch (caught) {
      if (caught instanceof ApiError) {
        setError(
          caught.status === 503
            ? "Ассистент недоступен. Проверьте запущена ли Ollama"
            : caught.message
        );
      } else if (caught instanceof Error) {
        setError(caught.message);
      } else {
        setError("Не удалось получить ответ от ассистента");
      }
    } finally {
      setLoading(false);
    }
  }

  function clearHistory() {
    setMessages([]);
    setPendingBulkDelete(null);
    setError(null);
  }

  return (
    <div className="flex h-[calc(100vh-4rem)] flex-col p-4 md:p-6">
      <div className="mx-auto flex h-full w-full max-w-4xl flex-col overflow-hidden rounded-xl border border-gray-300 bg-white shadow-sm">
        <div className="flex items-center justify-between gap-3 border-b border-gray-200 px-4 py-3 md:px-6">
          <div>
            <h1 className="text-lg font-bold text-gray-900">🤖 AI Ассистент</h1>
            <p className="text-xs text-gray-500">Локальная модель Qwen 2.5 через Ollama</p>
          </div>
          <button
            type="button"
            onClick={clearHistory}
            disabled={messages.length === 0 && !error}
            className="rounded-md border border-gray-300 px-3 py-1.5 text-sm text-gray-700 transition hover:bg-gray-50 disabled:cursor-not-allowed disabled:opacity-50"
          >
            Очистить историю
          </button>
        </div>

        <div className="flex-1 overflow-y-auto bg-slate-50 p-4 md:p-6">
          {messages.length === 0 ? (
            <div className="flex h-full flex-col items-center justify-center text-center">
              <div className="text-4xl" aria-hidden>
                🤖
              </div>
              <h2 className="mt-3 text-base font-semibold text-gray-900">
                Чем помочь с расписанием?
              </h2>
              <p className="mt-1 max-w-md text-sm text-gray-500">
                Задайте вопрос или попросите сформировать JSON-правило для генератора.
              </p>
              <div className="mt-5 flex flex-wrap justify-center gap-2">
                {suggestions.map((suggestion) => (
                  <button
                    key={suggestion}
                    type="button"
                    onClick={() => handleSend(suggestion)}
                    disabled={loading}
                    className="rounded-full border border-gray-300 bg-white px-3 py-1.5 text-xs text-gray-700 transition hover:border-blue-300 hover:text-blue-700 disabled:opacity-50"
                  >
                    {suggestion}
                  </button>
                ))}
              </div>
            </div>
          ) : (
            <div className="space-y-4">
              {messages.map((message) => (
                <ChatMessage key={message.id} message={message} />
              ))}
              {loading ? (
                <div className="flex justify-start">
                  <div className="rounded-2xl rounded-bl-sm border border-gray-200 bg-gray-100 px-4 py-3">
                    <div className="flex items-center gap-2 text-xs text-gray-500">
                      <span>Ассистент печатает</span>
                      <span className="flex gap-1">
                        <span className="h-1.5 w-1.5 animate-bounce rounded-full bg-gray-500 [animation-delay:-0.3s]" />
                        <span className="h-1.5 w-1.5 animate-bounce rounded-full bg-gray-500 [animation-delay:-0.15s]" />
                        <span className="h-1.5 w-1.5 animate-bounce rounded-full bg-gray-500" />
                      </span>
                    </div>
                  </div>
                </div>
              ) : null}
            </div>
          )}
          <div ref={bottomRef} />
        </div>

        {error ? (
          <div className="mx-3 mt-3 rounded-md border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-700">
            {error}
          </div>
        ) : null}

        <ChatInput onSend={handleSend} disabled={loading} />
      </div>
    </div>
  );
}
