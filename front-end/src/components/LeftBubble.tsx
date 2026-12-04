import { Box, SvgIcon, Tooltip } from '@mui/material';
import { blue } from '@mui/material/colors';
import ReactMarkdown from 'react-markdown';
import type { Components } from 'react-markdown';
import remarkGfm from 'remark-gfm';
import { makeStyles } from 'tss-react/mui';
import type { CSSObject } from 'tss-react';
import type { Citation } from '../services/ClaudeService';

interface LeftBubbleProps {
  text: string;
  json?: boolean;
  toolUsed?: boolean;
  citations?: Citation[];
}

// While streaming the JSON is incomplete and won't parse, so fall back to the raw text.
const formatJson = (text: string) => {
  try {
    return JSON.stringify(JSON.parse(text), null, 2);
  } catch {
    return text;
  }
};

const CITATION_PREFIX = '#citation-';

// Turns the back-end's [n] markers into links the markdown renderer hands to the citation component.
const linkCitations = (text: string, count: number) => {
  return text.replace(/\[(\d+)\](?!\()/g, (marker, number) => (
    Number(number) >= 1 && Number(number) <= count ? `[${number}](${CITATION_PREFIX}${number})` : marker
  ));
};

const ToolUsedIcon = () => (
  <SvgIcon fontSize="small" color="warning">
    <path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2m1 15h-2v-2h2zm0-4h-2V7h2z" />
  </SvgIcon>
);

const useStyles = makeStyles()((theme) => ({
  root: {
    alignSelf: 'flex-start',
    maxWidth: '75%',
    padding: theme.spacing(1, 1.5),
    backgroundColor: blue[50],
    borderRadius: theme.spacing(2),
    borderBottomLeftRadius: 0,
    position: 'relative',
    marginLeft: 10,
    '&::after': {
      content: '""',
      position: 'absolute',
      bottom: 0,
      left: -10,
      borderBottom: `10px solid ${blue[50]}`,
      borderLeft: '10px solid transparent',
    },
  },
  toolUsed: {
    position: 'absolute',
    top: -5,
    right: -10,
    display: 'flex',
  },
  citation: {
    color: blue[700],
    cursor: 'help',
    fontWeight: theme.typography.fontWeightMedium,
  },
  citationUrl: {
    color: 'inherit',
    wordBreak: 'break-all',
  },
  text: {
    ...(theme.typography.body1 as CSSObject),
    wordBreak: 'break-word',
    '& > :first-child': {
      marginTop: 0,
    },
    '& > :last-child': {
      marginBottom: 0,
    },
    '& p, & ul, & ol, & pre': {
      margin: theme.spacing(1, 0),
    },
    '& code': {
      fontFamily: 'monospace',
      backgroundColor: blue[100],
      padding: theme.spacing(0.25, 0.5),
      borderRadius: 4,
    },
    '& pre': {
      overflowX: 'auto',
      backgroundColor: blue[100],
      padding: theme.spacing(1),
      borderRadius: 4,
    },
    '& pre code': {
      padding: 0,
    },
    '& table': {
      display: 'block',
      overflowX: 'auto',
      borderCollapse: 'collapse',
      margin: theme.spacing(1, 0),
    },
    '& th, & td': {
      border: `1px solid ${blue[200]}`,
      padding: theme.spacing(0.5, 1),
    },
    '& th': {
      backgroundColor: blue[100],
    },
    '& ul.contains-task-list': {
      listStyle: 'none',
      paddingLeft: theme.spacing(1),
    },
  },
}));

const LeftBubble = ({ text, json = false, toolUsed = false, citations = [] }: LeftBubbleProps) => {
  const { classes } = useStyles();

  const components: Components = {
    a: ({ node: _node, href, children, ...props }) => {
      const citation = href?.startsWith(CITATION_PREFIX) ? citations[Number(href.slice(CITATION_PREFIX.length)) - 1] : undefined;

      if (!citation) {
        return <a href={href} {...props}>{children}</a>;
      }

      return (
        <Tooltip
          title={
            <>
              <div>{citation.title}</div>
              {citation.url && (
                <a className={classes.citationUrl} href={citation.url} target="_blank" rel="noreferrer">{citation.url}</a>
              )}
            </>
          }
        >
          <sup className={classes.citation}>[{children}]</sup>
        </Tooltip>
      );
    },
  };

  return (
    <Box className={classes.root}>
      <Box className={classes.text}>
        {json ? (
          <pre><code>{formatJson(text)}</code></pre>
        ) : (
          <ReactMarkdown remarkPlugins={[remarkGfm]} components={components}>
            {linkCitations(text, citations.length)}
          </ReactMarkdown>
        )}
      </Box>
      {toolUsed && (
        <Tooltip title="Tool used here!">
          <Box className={classes.toolUsed}>
            <ToolUsedIcon />
          </Box>
        </Tooltip>
      )}
    </Box>
  );
};

export default LeftBubble;
