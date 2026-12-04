import { useEffect, useRef, useState } from 'react';
import type { ChangeEvent, KeyboardEvent } from 'react';
import { Box, Button, Chip, IconButton, SvgIcon, TextField, Tooltip } from '@mui/material';
import { makeStyles } from 'tss-react/mui';
import { AgentService } from '../services/AgentService';
import type { ClaudeMessage, ClaudeService } from '../services/ClaudeService';
import { ConfigService } from '../services/ConfigService';
import type { Config } from '../services/ConfigService';
import { SchemaService } from '../services/SchemaService';
import { UploadService } from '../services/UploadService';
import type { UploadedFile } from '../services/UploadService';
import ErrorBubble from './ErrorBubble';
import LeftBubble from './LeftBubble';
import RightBubble from './RightBubble';
import SettingsModal from './SettingsModal';

interface ChatMessage extends ClaudeMessage {
  json?: boolean;
  error?: boolean;
}

const getErrorMessage = (error: unknown) => {
  return error instanceof Error ? error.message : String(error);
};

const GearIcon = () => (
  <SvgIcon>
    <path d="M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58a.49.49 0 0 0 .12-.61l-1.92-3.32a.488.488 0 0 0-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54a.484.484 0 0 0-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z" />
  </SvgIcon>
);

const PaperclipIcon = () => (
  <SvgIcon>
    <path d="M16.5 6v11.5c0 2.21-1.79 4-4 4s-4-1.79-4-4V5a2.5 2.5 0 0 1 5 0v10.5c0 .55-.45 1-1 1s-1-.45-1-1V6H10v9.5a2.5 2.5 0 0 0 5 0V5c0-2.21-1.79-4-4-4S7 2.79 7 5v12.5c0 3.04 2.46 5.5 5.5 5.5s5.5-2.46 5.5-5.5V6h-1.5z" />
  </SvgIcon>
);

const ACCEPTED_FILES = '.pdf,.txt,.jpg,.jpeg,.png,.gif,.webp';

const useStyles = makeStyles()((theme) => ({
  container: {
    height: '100%',
    display: 'flex',
    flexDirection: 'column',
    gap: theme.spacing(2),
    padding: theme.spacing(2),
    border: `1px solid ${theme.palette.divider}`,
    borderRadius: theme.shape.borderRadius,
    boxSizing: 'border-box',
  },
  messages: {
    flex: 1,
    overflowY: 'auto',
    display: 'flex',
    flexDirection: 'column',
    gap: theme.spacing(1),
  },
  attachments: {
    display: 'flex',
    flexWrap: 'wrap',
    gap: theme.spacing(1),
  },
  inputRow: {
    display: 'flex',
    gap: theme.spacing(1),
    alignItems: 'inherit',
  },
}));

interface ChatProps {
  claudeService: ClaudeService;
}

const Chat = ({ claudeService }: ChatProps) => {
  const { classes } = useStyles();
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [config, setConfig] = useState<Config>({ agentName: '', schemaName: '', streaming: false, thinking: true, effort: '', citations: false });
  const [agentService] = useState(() => new AgentService());
  const [schemaService] = useState(() => new SchemaService());
  const [configService] = useState(() => new ConfigService());
  const [uploadService] = useState(() => new UploadService());
  const [agents, setAgents] = useState<string[]>([]);
  const [schemas, setSchemas] = useState<string[]>([]);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [input, setInput] = useState('');
  const [loading, setLoading] = useState(false);
  const [attachments, setAttachments] = useState<UploadedFile[]>([]);
  const [uploading, setUploading] = useState(false);
  const fileInputRef = useRef<HTMLInputElement>(null);

  // Starts a fresh conversation on the back-end, since its history outlives page reloads.
  useEffect(() => {
    claudeService.reset().catch((error) => console.error('Failed to reset the conversation:', error));
    agentService.getAgents().then(setAgents).catch((error) => console.error('Failed to load agents:', error));
    schemaService.getSchemas().then(setSchemas).catch((error) => console.error('Failed to load schemas:', error));
    configService.getConfig().then(setConfig).catch((error) => console.error('Failed to load config:', error));
  }, []);

  const appendToLastMessage = (text: string) => {
    setMessages((previous) => {
      const lastMessage = previous[previous.length - 1];

      return [...previous.slice(0, -1), { ...lastMessage, content: lastMessage.content + text }];
    });
  };

  const handleFileSelected = async (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];

    // Clears the input so the same file can be picked again.
    event.target.value = '';

    if (!file) {
      return;
    }

    setUploading(true);

    try {
      const upload = await uploadService.upload(file);

      setAttachments((previous) => [...previous, upload]);
    } catch (error) {
      console.error('Failed to upload file:', error);
    } finally {
      setUploading(false);
    }
  };

  const handleRemoveAttachment = async (id: string) => {
    try {
      await uploadService.delete(id);

      setAttachments((previous) => previous.filter((attachment) => attachment.id !== id));
    } catch (error) {
      console.error('Failed to delete file:', error);
    }
  };

  const handleSaveConfig = async (newConfig: Config) => {
    try {
      await configService.saveConfig(newConfig);

      setConfig(newConfig);
      setSettingsOpen(false);
    } catch (error) {
      console.error('Failed to save config:', error);
    }
  };

  const handleSubmit = async () => {
    const text = input.trim();

    if (!text || loading || uploading) {
      return;
    }

    const fileIds = attachments.map((attachment) => attachment.id);

    setMessages((previous) => [...previous, { role: 'user', content: text }]);
    setInput('');
    setAttachments([]);
    setLoading(true);

    try {
      const json = !!config.schemaName;

      if (config.streaming) {
        setMessages((previous) => [...previous, { role: 'assistant', content: '', json }]);
        const lastMessage = await claudeService.sendMessageStream(text, appendToLastMessage, fileIds);
        const toolUsed = lastMessage?.toolUsed;
        const citations = lastMessage?.citations;

        // The streamed text has no citation markers, so swap in the final text that carries them.
        setMessages((previous) => {
          const streamed = previous[previous.length - 1];
          const content = citations?.length && lastMessage ? lastMessage.content : streamed.content;

          return [...previous.slice(0, -1), { ...streamed, content, toolUsed, citations }];
        });
      } else {
        const lastMessage = await claudeService.sendMessage(text, fileIds);

        if (lastMessage?.role === 'assistant') {
          setMessages((previous) => [...previous, { ...lastMessage, json }]);
        }
      }
    } catch (error) {
      console.error('Failed to send message to Claude:', error);

      // Replace the empty streaming placeholder (if any) with the error bubble.
      setMessages((previous) => {
        const lastMessage = previous[previous.length - 1];
        const base = lastMessage?.role === 'assistant' && !lastMessage.content ? previous.slice(0, -1) : previous;

        return [...base, { role: 'assistant', content: getErrorMessage(error), error: true }];
      });
    } finally {
      setLoading(false);
    }
  };

  const handleKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      handleSubmit();
    }
  };

  return (
    <Box className={classes.container}>
      <Box className={classes.messages}>
        {messages.map((message, index) => (
          message.error ?
            <ErrorBubble key={index} text={message.content} /> :
          message.role === 'user' ?
            <RightBubble key={index} text={message.content} /> :
            <LeftBubble key={index} text={message.content} json={message.json} toolUsed={message.toolUsed} citations={message.citations} />
        ))}
      </Box>
      {attachments.length > 0 && (
        <Box className={classes.attachments}>
          {attachments.map((attachment) => (
            <Chip
              key={attachment.id}
              size="small"
              label={attachment.filename}
              onDelete={() => handleRemoveAttachment(attachment.id)}
            />
          ))}
        </Box>
      )}
      <Box className={classes.inputRow}>
        <Tooltip title="Settings">
          <IconButton onClick={() => setSettingsOpen(true)}>
            <GearIcon />
          </IconButton>
        </Tooltip>
        <Tooltip title="Attach file">
          <span>
            <IconButton onClick={() => fileInputRef.current?.click()} disabled={uploading || loading}>
              <PaperclipIcon />
            </IconButton>
          </span>
        </Tooltip>
        <input
          hidden
          type="file"
          accept={ACCEPTED_FILES}
          ref={fileInputRef}
          onChange={handleFileSelected}
        />
        <TextField
          fullWidth
          multiline
          size="small"
          maxRows={3}
          placeholder="Type a message..."
          value={input}
          onChange={(event) => setInput(event.target.value)}
          onKeyDown={handleKeyDown}
        />
        <Button variant="contained" onClick={handleSubmit} disabled={loading || uploading}>
          Send
        </Button>
      </Box>
      <SettingsModal
        open={settingsOpen}
        agents={agents}
        schemas={schemas}
        config={config}
        onClose={() => setSettingsOpen(false)}
        onSave={handleSaveConfig}
      />
    </Box>
  );
};

export default Chat;
