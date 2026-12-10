import { useNavigate } from 'react-router-dom';
import { isInteractiveRowTarget, isRowOpenKey } from '@shared/utils/clickableRow.js';

export default function ClickableOrderRow({
  as: Tag = 'div',
  to,
  onOpen,
  className = '',
  children,
  ...rest
}) {
  const navigate = useNavigate();
  const open = () => {
    if (onOpen) onOpen();
    else if (to) navigate(to);
  };
  const handleClick = (event) => {
    if (isInteractiveRowTarget(event.target)) return;
    open();
  };
  const handleKeyDown = (event) => {
    if (!isRowOpenKey(event.key) || isInteractiveRowTarget(event.target)) return;
    event.preventDefault();
    open();
  };
  return (
    <Tag
      role="link"
      tabIndex={0}
      className={className}
      onClick={handleClick}
      onKeyDown={handleKeyDown}
      {...rest}
    >
      {children}
    </Tag>
  );
}
