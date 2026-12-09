import { OrdersListPage } from '@shared/components/OrdersPages.jsx';
import NewOrderForm, { NewOrderHeading } from '@features/staff/components/NewOrderForm.jsx';

export function StaffOrdersPage() { return <OrdersListPage />; }

export function NewOrderPage() { return <><NewOrderHeading /><NewOrderForm /></>; }
export default StaffOrdersPage;
