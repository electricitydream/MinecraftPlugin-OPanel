import { toast } from "sonner";
import { WebSocketClient } from ".";
import { $ } from "../i18n";

export interface ChatMessage {
  id?: string
  time: number
  name: string
  uuid?: string
  text: string
}

export type ChatMessageType = (
  /* server packet */
  "init"
  | "message"
  | "clear"
  | "send-failed"
  /* client packet */
  | "send"
  | "send-to"
);

export class ChatClient extends WebSocketClient<ChatMessageType> {
  constructor() {
    super("/socket/chat");
  }

  protected override onOpen() {
    console.log("Chat connected.");
  }

  protected override onClose() {
    console.log("Chat disconnected.");
  }

  protected override onError(err: Event) {
    console.log("Chat connection failed. ", err);
    toast.error($("chat.ws.error"));
  }
}
