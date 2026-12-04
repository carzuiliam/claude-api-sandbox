import { useEffect, useState } from 'react';
import {
  Button,
  Checkbox,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControl,
  FormControlLabel,
  FormLabel,
  MenuItem,
  TextField,
} from '@mui/material';
import { makeStyles } from 'tss-react/mui';
import type { Config } from '../services/ConfigService';

interface SettingsModalProps {
  open: boolean;
  agents: string[];
  schemas: string[];
  config: Config;
  onClose: () => void;
  onSave: (config: Config) => void;
}

const useStyles = makeStyles()((theme) => ({
  content: {
    display: 'flex',
    flexDirection: 'column',
    gap: theme.spacing(3),
    paddingTop: `${theme.spacing(1)} !important`,
  },
  group: {
    display: 'flex',
    flexDirection: 'column',
    gap: theme.spacing(2),
    padding: theme.spacing(1, 2, 2),
    border: `1px solid ${theme.palette.divider}`,
    borderRadius: theme.shape.borderRadius,
  },
  legend: {
    padding: theme.spacing(0, 0.5),
    fontSize: theme.typography.body2.fontSize,
  },
}));

interface ResourceSelectProps {
  value: string;
  options: string[];
  disabled?: boolean;
  onChange: (value: string) => void;
}

const ResourceSelect = ({ value, options, disabled = false, onChange }: ResourceSelectProps) => (
  <TextField
    select
    fullWidth
    size="small"
    value={value}
    disabled={disabled}
    onChange={(event) => onChange(event.target.value)}
    slotProps={{ select: { displayEmpty: true } }}
  >
    <MenuItem value="">None</MenuItem>
    {options.map((option) => (
      <MenuItem key={option} value={option}>{option}</MenuItem>
    ))}
  </TextField>
);

const SettingsModal = ({
  open,
  agents,
  schemas,
  config,
  onClose,
  onSave,
}: SettingsModalProps) => {
  const { classes } = useStyles();
  const [draft, setDraft] = useState<Config>(config);

  // Discards unsaved changes whenever the modal opens.
  useEffect(() => {
    if (open) {
      setDraft(config);
    }
  }, [open, config]);

  return (
    <Dialog open={open} onClose={onClose} fullWidth maxWidth="xs">
      <DialogTitle>Settings</DialogTitle>
      <DialogContent className={classes.content}>
        <FormControl component="fieldset" className={classes.group}>
          <FormLabel component="legend" className={classes.legend}>Flags</FormLabel>
          <FormControlLabel
            label="Enable Streaming"
            control={
              <Checkbox
                checked={draft.streaming}
                onChange={(event) => setDraft({ ...draft, streaming: event.target.checked })}
              />
            }
          />
          <FormControlLabel
            label="Extended Thinking"
            control={
              <Checkbox
                checked={draft.thinking}
                onChange={(event) => setDraft({ ...draft, thinking: event.target.checked })}
              />
            }
          />
          <FormControlLabel
            label="Citations"
            control={
              <Checkbox
                checked={draft.citations}
                onChange={(event) => setDraft({ ...draft, citations: event.target.checked })}
              />
            }
          />
        </FormControl>
        <FormControl component="fieldset" className={classes.group}>
          <FormLabel component="legend" className={classes.legend}>Agent</FormLabel>
          <ResourceSelect
            value={draft.agentName}
            options={agents}
            onChange={(value) => setDraft({ ...draft, agentName: value })}
          />
        </FormControl>
        <FormControl component="fieldset" className={classes.group}>
          <FormLabel component="legend" className={classes.legend}>Schema</FormLabel>
          <ResourceSelect
            value={draft.schemaName}
            options={schemas}
            onChange={(value) => setDraft({ ...draft, schemaName: value })}
          />
        </FormControl>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Close</Button>
        <Button variant="contained" onClick={() => onSave(draft)}>Save</Button>
      </DialogActions>
    </Dialog>
  );
};

export default SettingsModal;
